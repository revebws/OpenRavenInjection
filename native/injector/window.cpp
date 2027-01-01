#include "window.h"

#include <windowsx.h>

#include <d2d1.h>
#include <dwmapi.h>
#include <dwrite_3.h>
#include <shellapi.h>
#include <shobjidl.h>
#include <wrl/client.h>

#include <algorithm>
#include <cmath>
#include <optional>
#include <string>
#include <thread>
#include <vector>

#include "attach.h"
#include "config.h"
#include "forge_mod.h"
#include "payload.h"
#include "resource_ids.h"
#include "targets.h"
#include "updates.h"
#include "util.h"

using Microsoft::WRL::ComPtr;

namespace raven {
namespace {

constexpr float kWidth = 420, kHeight = 230;
constexpr UINT WM_APP_PROGRESS = WM_APP + 1; // lParam: Progress*
constexpr UINT WM_APP_DONE = WM_APP + 2;     // lParam: Result*
constexpr UINT_PTR kRefreshTimer = 1, kAnimationTimer = 2, kCloseTimer = 3;

D2D1_COLOR_F color(unsigned rgb, float alpha = 1) {
    return D2D1::ColorF(rgb, alpha);
}

void check(HRESULT result) {
    if (FAILED(result)) throw std::runtime_error("The injector renderer could not be initialized");
}

enum class Item { None, Close, Selector, Inject, Forge, Logs, Copy, Option };

struct Hit {
    Item item = Item::None;
    int option = 0;
    bool operator==(const Hit&) const = default;
};

enum class Phase { Idle, Working, Done, Failed };

class Window {
public:
    int run(HINSTANCE instance) {
        create_text_formats();
        WNDCLASSEXW type{sizeof(type)};
        type.lpfnWndProc = [](HWND window, UINT message, WPARAM w, LPARAM l) -> LRESULT {
            if (message == WM_NCCREATE) {
                SetWindowLongPtrW(window, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(reinterpret_cast<CREATESTRUCTW*>(l)->lpCreateParams));
            }
            auto* self = reinterpret_cast<Window*>(GetWindowLongPtrW(window, GWLP_USERDATA));
            if (!self) return DefWindowProcW(window, message, w, l);
            self->window_ = window;
            return self->handle(message, w, l);
        };
        type.hInstance = instance;
        type.hIcon = LoadIconW(instance, MAKEINTRESOURCEW(RID_ICON));
        type.hCursor = LoadCursorW(nullptr, IDC_ARROW);
        type.lpszClassName = kWindowClass;
        RegisterClassExW(&type);

        POINT origin{};
        const HMONITOR monitor = MonitorFromPoint(origin, MONITOR_DEFAULTTOPRIMARY);
        MONITORINFO info{sizeof(info)};
        GetMonitorInfoW(monitor, &info);
        if (!CreateWindowExW(WS_EX_APPWINDOW, kWindowClass, L"RavenInjection", WS_POPUP | WS_SYSMENU | WS_MINIMIZEBOX, info.rcWork.left, info.rcWork.top,
                100, 100, nullptr, nullptr, instance, this)) {
            throw windows_error("The injector window could not be created");
        }
        scale_ = static_cast<float>(GetDpiForWindow(window_)) / 96.f;
        const int width = std::lround(kWidth * scale_), height = std::lround(kHeight * scale_);
        SetWindowPos(window_, nullptr, (info.rcWork.left + info.rcWork.right - width) / 2, (info.rcWork.top + info.rcWork.bottom - height) / 2,
            width, height, SWP_NOZORDER);
        const DWM_WINDOW_CORNER_PREFERENCE corners = DWMWCP_ROUND;
        DwmSetWindowAttribute(window_, DWMWA_WINDOW_CORNER_PREFERENCE, &corners, sizeof(corners));
        refresh_targets();
        SetTimer(window_, kRefreshTimer, 1000, nullptr);
        ShowWindow(window_, SW_SHOW);
        SetForegroundWindow(window_);

        MSG message;
        while (GetMessageW(&message, nullptr, 0, 0) > 0) {
            TranslateMessage(&message);
            DispatchMessageW(&message);
        }
        if (worker_.joinable()) worker_.join(); // never leave a bootstrap half done
        return static_cast<int>(message.wParam);
    }

private:
    // ------------------------------------------------------------------ layout, in 96 dpi units
    static constexpr D2D1_RECT_F kClose{372, 17, 402, 47};
    static constexpr D2D1_RECT_F kSelector{72, 68, 348, 104};
    static constexpr D2D1_RECT_F kForge{24, 194, 170, 214};
    static constexpr D2D1_RECT_F kLogs{72, 168, 140, 188};
    static constexpr D2D1_RECT_F kCopy{150, 168, 224, 188};

    bool selector_visible() const { return !targets_.empty() && phase_ != Phase::Working; }
    D2D1_RECT_F inject_rect() const { return selector_visible() ? D2D1::RectF(72, 112, 348, 156) : D2D1::RectF(72, 98, 348, 150); }
    D2D1_RECT_F option_rect(int index) const {
        const float top = kSelector.bottom + 4 + 30.f * static_cast<float>(index);
        return {kSelector.left, top, kSelector.right, top + 30};
    }
    int visible_options() const { return static_cast<int>((std::min)(targets_.size(), std::size_t{4})); }

    static bool inside(const D2D1_RECT_F& rect, float x, float y) {
        return x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom;
    }

    Hit hit_test(float x, float y) const {
        if (inside(kClose, x, y)) return {Item::Close};
        if (open_) {
            for (int i = 0; i < visible_options(); ++i) {
                if (inside(option_rect(i), x, y)) return {Item::Option, i};
            }
        }
        if (selector_visible() && inside(kSelector, x, y)) return {Item::Selector};
        if (open_) return {};
        if (inside(inject_rect(), x, y) && can_inject()) return {Item::Inject};
        if (phase_ == Phase::Failed && inside(kLogs, x, y)) return {Item::Logs};
        if (phase_ == Phase::Failed && inside(kCopy, x, y)) return {Item::Copy};
        if (phase_ != Phase::Working && inside(kForge, x, y)) return {Item::Forge};
        return {};
    }

    // ------------------------------------------------------------------ state
    const Target* selected() const {
        for (const Target& target : targets_) {
            if (target.pid == selected_) return &target;
        }
        return nullptr;
    }

    bool can_inject() const {
        const Target* target = selected();
        return target && target->x64 && phase_ != Phase::Working && phase_ != Phase::Done;
    }

    void refresh_targets() {
        if (phase_ == Phase::Working) return;
        const auto previous = std::move(targets_);
        targets_ = find_targets();
        if (!selected()) selected_ = targets_.empty() ? 0 : targets_.front().pid;
        if (targets_.empty()) open_ = false;
        const bool same = std::ranges::equal(previous, targets_, [](const Target& a, const Target& b) { return a.pid == b.pid && a.title == b.title; });
        if (!same) InvalidateRect(window_, nullptr, FALSE);
    }

    void inject() {
        const Target* target = selected();
        if (!can_inject() || !target) return;
        if (worker_.joinable()) worker_.join();
        open_ = false;
        phase_ = Phase::Working;
        progress_ = {};
        progress_.text = L"Preparing client";
        notice_.clear();
        SetTimer(window_, kAnimationTimer, 16, nullptr);
        InvalidateRect(window_, nullptr, FALSE);
        worker_ = std::thread([window = window_, target = *target] {
            const auto post = [window](const Progress& progress) {
                auto* copy = new Progress(progress);
                if (!PostMessageW(window, WM_APP_PROGRESS, 0, reinterpret_cast<LPARAM>(copy))) delete copy;
            };
            auto result = std::make_unique<Result>();
            try {
                const auto package = prepare_package([&](double value, const std::wstring& text) { post({value * 0.02, false, false, text}); });
                *result = attach(target, "inject", {}, package, post);
            } catch (const std::exception& error) {
                result->message = to_wide(error.what());
            }
            if (PostMessageW(window, WM_APP_DONE, 0, reinterpret_cast<LPARAM>(result.get()))) result.release();
        });
    }

    void finished(const Result& result) {
        KillTimer(window_, kAnimationTimer);
        result_ = result;
        phase_ = result.ready ? Phase::Done : Phase::Failed;
        if (hidden_) {
            if (result.ready) return DestroyWindow(window_), void();
            hidden_ = false;
            ShowWindow(window_, SW_SHOW);
        }
        if (result.ready) SetTimer(window_, kCloseTimer, 1800, nullptr);
        InvalidateRect(window_, nullptr, FALSE);
    }

    void install_forge() {
        try {
            const auto mods = pick_folder(default_mods_directory());
            if (!mods) return;
            const auto path = install_forge_mod(*mods);
            notice_ = L"Installed: " + path.filename().wstring();
            phase_ = Phase::Idle;
        } catch (const std::exception& error) {
            result_ = {};
            result_.message = to_wide(error.what());
            phase_ = Phase::Failed;
        }
        InvalidateRect(window_, nullptr, FALSE);
    }

    std::optional<std::filesystem::path> pick_folder(const std::filesystem::path& initial) const {
        ComPtr<IFileOpenDialog> dialog;
        check(CoCreateInstance(CLSID_FileOpenDialog, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&dialog)));
        dialog->SetOptions(FOS_PICKFOLDERS | FOS_FORCEFILESYSTEM);
        dialog->SetTitle(L"Select the mods folder of a Forge 1.8.9 profile");
        dialog->SetOkButtonLabel(L"Install here");
        std::error_code ignored;
        const auto start = std::filesystem::is_directory(initial, ignored) ? initial : initial.parent_path();
        ComPtr<IShellItem> folder;
        if (SUCCEEDED(SHCreateItemFromParsingName(start.c_str(), nullptr, IID_PPV_ARGS(&folder)))) dialog->SetFolder(folder.Get());
        if (FAILED(dialog->Show(window_))) return std::nullopt; // cancelled
        ComPtr<IShellItem> item;
        wchar_t* path = nullptr;
        if (FAILED(dialog->GetResult(&item)) || FAILED(item->GetDisplayName(SIGDN_FILESYSPATH, &path))) return std::nullopt;
        std::filesystem::path result(path);
        CoTaskMemFree(path);
        return result;
    }

    void copy_error() {
        const std::wstring text = result_.message + L"\r\nLogs: " + result_.session.wstring();
        if (!OpenClipboard(window_)) return;
        EmptyClipboard();
        const std::size_t bytes = (text.size() + 1) * sizeof(wchar_t);
        if (HGLOBAL memory = GlobalAlloc(GMEM_MOVEABLE, bytes)) {
            if (void* data = GlobalLock(memory)) {
                std::copy_n(text.c_str(), text.size() + 1, static_cast<wchar_t*>(data));
                GlobalUnlock(memory);
            }
            if (!SetClipboardData(CF_UNICODETEXT, memory)) GlobalFree(memory);
        }
        CloseClipboard();
        copied_ = true;
        InvalidateRect(window_, nullptr, FALSE);
    }

    void close() {
        if (phase_ == Phase::Working) { // keep going in the background
            hidden_ = true;
            ShowWindow(window_, SW_HIDE);
        } else {
            DestroyWindow(window_);
        }
    }

    void click(const Hit& hit) {
        switch (hit.item) {
        case Item::Close: return close();
        case Item::Selector: open_ = !open_; break;
        case Item::Option:
            selected_ = targets_[static_cast<std::size_t>(hit.option)].pid;
            open_ = false;
            if (phase_ != Phase::Working) phase_ = Phase::Idle;
            break;
        case Item::Inject: copied_ = false; return inject();
        case Item::Forge: return install_forge();
        case Item::Logs: ShellExecuteW(window_, L"open", result_.session.c_str(), nullptr, nullptr, SW_SHOWNORMAL); break;
        case Item::Copy: return copy_error();
        case Item::None: open_ = false; break;
        }
        InvalidateRect(window_, nullptr, FALSE);
    }

    // ------------------------------------------------------------------ messages
    LRESULT handle(UINT message, WPARAM w, LPARAM l) {
        const float x = static_cast<float>(GET_X_LPARAM(l)) / scale_, y = static_cast<float>(GET_Y_LPARAM(l)) / scale_;
        switch (message) {
        case WM_PAINT: {
            PAINTSTRUCT paint;
            BeginPaint(window_, &paint);
            try {
                draw();
            } catch (const std::exception&) { // device lost while creating resources: retry with a new target
                target_.Reset();
            }
            EndPaint(window_, &paint);
            return 0;
        }
        case WM_ERASEBKGND: return 1;
        case WM_SIZE:
            if (target_) target_->Resize(D2D1::SizeU(LOWORD(l), HIWORD(l)));
            return 0;
        case WM_DPICHANGED: {
            scale_ = static_cast<float>(HIWORD(w)) / 96.f;
            const RECT& area = *reinterpret_cast<const RECT*>(l);
            target_.Reset();
            SetWindowPos(window_, nullptr, area.left, area.top, area.right - area.left, area.bottom - area.top, SWP_NOZORDER | SWP_NOACTIVATE);
            InvalidateRect(window_, nullptr, FALSE);
            return 0;
        }
        case WM_MOUSEMOVE: {
            const Hit hit = hit_test(x, y);
            if (hit != hover_) {
                hover_ = hit;
                InvalidateRect(window_, nullptr, FALSE);
            }
            TRACKMOUSEEVENT track{sizeof(track), TME_LEAVE, window_, 0};
            TrackMouseEvent(&track);
            return 0;
        }
        case WM_MOUSELEAVE:
            hover_ = {};
            InvalidateRect(window_, nullptr, FALSE);
            return 0;
        case WM_SETCURSOR:
            if (LOWORD(l) == HTCLIENT) {
                SetCursor(LoadCursorW(nullptr, hover_.item == Item::None ? IDC_ARROW : IDC_HAND));
                return TRUE;
            }
            break;
        case WM_LBUTTONDOWN:
            pressed_ = hit_test(x, y);
            if (pressed_.item == Item::None && !open_) { // drag the window by its background
                ReleaseCapture();
                SendMessageW(window_, WM_NCLBUTTONDOWN, HTCAPTION, 0);
            }
            return 0;
        case WM_LBUTTONUP:
            if (hit_test(x, y) == pressed_) click(pressed_);
            pressed_ = {};
            return 0;
        case WM_KEYDOWN:
            if (w == VK_RETURN) inject();
            if (w == VK_ESCAPE) close();
            if ((w == VK_DOWN || w == VK_UP) && !targets_.empty() && phase_ != Phase::Working) {
                std::size_t index = 0;
                while (index < targets_.size() && targets_[index].pid != selected_) ++index;
                index = (index + (w == VK_DOWN ? 1 : targets_.size() - 1)) % targets_.size();
                selected_ = targets_[index].pid;
                InvalidateRect(window_, nullptr, FALSE);
            }
            return 0;
        case WM_TIMER:
            if (w == kRefreshTimer) refresh_targets();
            if (w == kAnimationTimer) InvalidateRect(window_, nullptr, FALSE);
            if (w == kCloseTimer) DestroyWindow(window_);
            return 0;
        case WM_APP_PROGRESS: {
            const std::unique_ptr<Progress> progress(reinterpret_cast<Progress*>(l));
            progress_ = *progress;
            return 0;
        }
        case WM_APP_DONE: {
            const std::unique_ptr<Result> result(reinterpret_cast<Result*>(l));
            finished(*result);
            return 0;
        }
        case WM_CLOSE: close(); return 0;
        case WM_DESTROY: PostQuitMessage(0); return 0;
        default: break;
        }
        return DefWindowProcW(window_, message, w, l);
    }

    // ------------------------------------------------------------------ drawing
    void create_text_formats() {
        check(D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, factory_.GetAddressOf()));
        check(DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED, __uuidof(IDWriteFactory5), reinterpret_cast<IUnknown**>(write_.GetAddressOf())));
        ComPtr<IDWriteInMemoryFontFileLoader> loader;
        ComPtr<IDWriteFontSetBuilder1> builder;
        ComPtr<IDWriteFontSet> set;
        check(write_->CreateInMemoryFontFileLoader(&loader));
        check(write_->RegisterFontFileLoader(loader.Get()));
        check(write_->CreateFontSetBuilder(&builder));
        for (const int id : {RID_FONT_REGULAR, RID_FONT_SEMIBOLD}) {
            const auto data = resource(id);
            ComPtr<IDWriteFontFile> file;
            check(loader->CreateInMemoryFontFileReference(write_.Get(), data.data(), static_cast<UINT32>(data.size()), nullptr, &file));
            check(builder->AddFontFile(file.Get()));
        }
        check(builder->CreateFontSet(&set));
        check(write_->CreateFontCollectionFromFontSet(set.Get(), &fonts_));

        title_ = format(21, DWRITE_FONT_WEIGHT_SEMI_BOLD, DWRITE_TEXT_ALIGNMENT_LEADING);
        button_ = format(14, DWRITE_FONT_WEIGHT_SEMI_BOLD, DWRITE_TEXT_ALIGNMENT_CENTER);
        body_ = format(12, DWRITE_FONT_WEIGHT_REGULAR, DWRITE_TEXT_ALIGNMENT_LEADING);
        small_ = format(11, DWRITE_FONT_WEIGHT_SEMI_BOLD, DWRITE_TEXT_ALIGNMENT_LEADING);
        small_right_ = format(11, DWRITE_FONT_WEIGHT_SEMI_BOLD, DWRITE_TEXT_ALIGNMENT_TRAILING);
        centered_ = format(11, DWRITE_FONT_WEIGHT_REGULAR, DWRITE_TEXT_ALIGNMENT_CENTER);
    }

    ComPtr<IDWriteTextFormat> format(float size, DWRITE_FONT_WEIGHT weight, DWRITE_TEXT_ALIGNMENT alignment) const {
        ComPtr<IDWriteTextFormat> result;
        check(write_->CreateTextFormat(L"Inter", fonts_.Get(), weight, DWRITE_FONT_STYLE_NORMAL, DWRITE_FONT_STRETCH_NORMAL, size, L"en-us", &result));
        result->SetTextAlignment(alignment);
        result->SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_CENTER);
        result->SetWordWrapping(DWRITE_WORD_WRAPPING_NO_WRAP);
        ComPtr<IDWriteInlineObject> ellipsis;
        const DWRITE_TRIMMING trimming{DWRITE_TRIMMING_GRANULARITY_CHARACTER, 0, 0};
        if (SUCCEEDED(write_->CreateEllipsisTrimmingSign(result.Get(), &ellipsis))) result->SetTrimming(&trimming, ellipsis.Get());
        return result;
    }

    ID2D1SolidColorBrush* brush(unsigned rgb, float alpha = 1) {
        brush_->SetColor(color(rgb, alpha));
        return brush_.Get();
    }

    void text(const std::wstring& value, const ComPtr<IDWriteTextFormat>& style, const D2D1_RECT_F& area, unsigned rgb, float alpha = 1) {
        target_->DrawTextW(value.c_str(), static_cast<UINT32>(value.size()), style.Get(), area, brush(rgb, alpha), D2D1_DRAW_TEXT_OPTIONS_CLIP);
    }

    void glow(float x, float y, float radius, unsigned rgb, float alpha) {
        const D2D1_GRADIENT_STOP stops[] = {{0, color(rgb, alpha)}, {1, color(rgb, 0)}};
        ComPtr<ID2D1GradientStopCollection> collection;
        ComPtr<ID2D1RadialGradientBrush> gradient;
        if (FAILED(target_->CreateGradientStopCollection(stops, 2, &collection)) ||
            FAILED(target_->CreateRadialGradientBrush(D2D1::RadialGradientBrushProperties({x, y}, {}, radius, radius), collection.Get(), &gradient))) {
            return;
        }
        target_->FillRectangle(D2D1::RectF(x - radius, y - radius, x + radius, y + radius), gradient.Get());
    }

    void panel(const D2D1_RECT_F& area, float radius, unsigned fill, unsigned border, float border_alpha) {
        const D2D1_ROUNDED_RECT shape{{area.left + .5f, area.top + .5f, area.right - .5f, area.bottom - .5f}, radius, radius};
        target_->FillRoundedRectangle(shape, brush(fill));
        target_->DrawRoundedRectangle(shape, brush(border, border_alpha), 1);
    }

    void draw_inject_button() {
        const D2D1_RECT_F area = inject_rect();
        const D2D1_ROUNDED_RECT shape{area, 10, 10};
        const bool active = can_inject() || phase_ == Phase::Working || phase_ == Phase::Done;
        const bool hovered = hover_.item == Item::Inject;
        const float strength = active ? 1.f : .45f;

        const D2D1_GRADIENT_STOP stops[] = {
            {0, color(hovered ? 0x3a3a48 : 0x2c2c36)}, {.5f, color(active ? (hovered ? 0x6b3550 : 0x562b41) : 0x35242f)}, {1, color(hovered ? 0x3a3a48 : 0x2c2c36)}};
        ComPtr<ID2D1GradientStopCollection> collection;
        ComPtr<ID2D1LinearGradientBrush> gradient;
        check(target_->CreateGradientStopCollection(stops, 3, &collection));
        check(target_->CreateLinearGradientBrush(D2D1::LinearGradientBrushProperties({area.left, 0}, {area.right, 0}), collection.Get(), &gradient));
        target_->FillRoundedRectangle(shape, gradient.Get());

        if (phase_ == Phase::Working) {
            target_->PushAxisAlignedClip(D2D1::RectF(area.left, area.bottom - 3, area.right, area.bottom), D2D1_ANTIALIAS_MODE_PER_PRIMITIVE);
            const float width = area.right - area.left;
            if (progress_.indeterminate) {
                const float phase = static_cast<float>(GetTickCount64() % 1400) / 1400.f;
                const float left = area.left - 80 + (width + 80) * phase;
                target_->FillRectangle(D2D1::RectF(left, area.top, left + 80, area.bottom), brush(0xd98ab0));
            } else {
                target_->FillRectangle(D2D1::RectF(area.left, area.top, area.left + width * static_cast<float>(progress_.value), area.bottom), brush(0xd98ab0));
            }
            target_->PopAxisAlignedClip();
        }
        target_->DrawRoundedRectangle(shape, brush(0xffffff, hovered ? .22f : .1f), 1);

        const std::wstring label = phase_ == Phase::Working ? L"Injecting  " + std::to_wstring(std::lround(progress_.value * 100)) + L"%"
            : phase_ == Phase::Done ? L"Injected" : phase_ == Phase::Failed ? L"Retry" : L"Inject";
        text(label, button_, area, 0xf4f1fa, strength);
    }

    void draw_status() {
        const D2D1_RECT_F area = D2D1::RectF(28, inject_rect().bottom + 2, 392, inject_rect().bottom + 26);
        if (phase_ == Phase::Working) return text(progress_.slow ? L"Still working. " + progress_.text : progress_.text, centered_, area, 0xa4a0b2);
        if (phase_ == Phase::Done) return text(L"Completed. This window will close shortly.", centered_, area, 0xa4a0b2);
        if (phase_ == Phase::Failed) {
            const D2D1_RECT_F line = D2D1::RectF(28, 48, 392, 66);
            text(result_.message, body_, line, 0xf08a9b);
            if (!result_.session.empty()) {
                text(L"Open logs", small_, kLogs, hover_.item == Item::Logs ? 0xf2debc : 0xc5b5a0);
            }
            return text(copied_ ? L"Copied" : L"Copy error", small_, kCopy, hover_.item == Item::Copy ? 0xf2debc : 0xc5b5a0);
        }
        if (!notice_.empty()) return text(notice_, centered_, area, 0x9fd6a8);
        const Target* target = selected();
        if (!target) return text(L"No Minecraft 1.8.9 instance was detected.", centered_, area, 0xa4a0b2);
        if (!target->x64) return text(L"This instance uses 32-bit Java. 64-bit Java is required.", centered_, area, 0xf08a9b);
    }

    void draw_selector() {
        if (!selector_visible()) return;
        panel(kSelector, 9, hover_.item == Item::Selector ? 0x292733 : 0x202027, 0xa9a0b8, .3f);
        const Target* target = selected();
        const auto label = [](const Target& item) { return item.client + L"  \u00b7  PID " + std::to_wstring(item.pid); };
        text(target ? label(*target) : L"Select Minecraft", body_, {kSelector.left + 12, kSelector.top, kSelector.right - 30, kSelector.bottom}, 0xf4f1fa);
        const float x = kSelector.right - 20, y = (kSelector.top + kSelector.bottom) / 2, tip = open_ ? -2.f : 2.f;
        target_->DrawLine({x - 4, y - tip}, {x, y + tip}, brush(0xa4a0b2), 1.4f);
        target_->DrawLine({x, y + tip}, {x + 4, y - tip}, brush(0xa4a0b2), 1.4f);
        if (!open_) return;

        const int count = visible_options();
        panel({kSelector.left, option_rect(0).top, kSelector.right, option_rect(count - 1).bottom}, 9, 0x202027, 0xa9a0b8, .3f);
        for (int i = 0; i < count; ++i) {
            const Target& item = targets_[static_cast<std::size_t>(i)];
            const D2D1_RECT_F row = option_rect(i);
            if (hover_ == Hit{Item::Option, i}) {
                target_->FillRoundedRectangle({{row.left + 3, row.top + 3, row.right - 3, row.bottom - 3}, 6, 6}, brush(0x30303a));
            }
            text(label(item), body_, {row.left + 12, row.top, row.right - 12, row.bottom}, item.pid == selected_ ? 0xf4f1fa : 0xa4a0b2);
        }
    }

    void draw() {
        if (!target_) {
            RECT client;
            GetClientRect(window_, &client);
            const auto properties = D2D1::RenderTargetProperties(D2D1_RENDER_TARGET_TYPE_DEFAULT, D2D1::PixelFormat(), 96 * scale_, 96 * scale_);
            check(factory_->CreateHwndRenderTarget(properties, D2D1::HwndRenderTargetProperties(window_, D2D1::SizeU(client.right, client.bottom)), &target_));
            check(target_->CreateSolidColorBrush(color(0), &brush_));
            target_->SetTextAntialiasMode(D2D1_TEXT_ANTIALIAS_MODE_GRAYSCALE);
        }
        target_->BeginDraw();
        target_->Clear(color(0x18181c));
        glow(40, 5, 90, 0x3a3560, .35f);
        text(L"RavenInjection", title_, {28, 26, 300, 54}, 0xf4f1fa);

        if (hover_.item == Item::Close) target_->FillRoundedRectangle({{kClose.left, kClose.top, kClose.right, kClose.bottom}, 7, 7}, brush(0x30303a));
        const float x = (kClose.left + kClose.right) / 2, y = (kClose.top + kClose.bottom) / 2;
        target_->DrawLine({x - 4, y - 4}, {x + 4, y + 4}, brush(0xc9c5d3), 1.4f);
        target_->DrawLine({x + 4, y - 4}, {x - 4, y + 4}, brush(0xc9c5d3), 1.4f);

        draw_inject_button();
        draw_status();
        if (phase_ != Phase::Working) text(L"Install Forge mod", small_, {28, kForge.top, kForge.right, kForge.bottom}, hover_.item == Item::Forge ? 0xf2debc : 0xc5b5a0);
        text(L"" RAVEN_BUILD L"  \u00b7  aurorq3", small_right_, {200, 194, 392, 214}, 0xa4a0b2, .8f);
        draw_selector();
        if (target_->EndDraw() == D2DERR_RECREATE_TARGET) {
            target_.Reset();
            InvalidateRect(window_, nullptr, FALSE);
        }
    }

    HWND window_ = nullptr;
    float scale_ = 1;
    ComPtr<ID2D1Factory> factory_;
    ComPtr<IDWriteFactory5> write_;
    ComPtr<IDWriteFontCollection1> fonts_;
    ComPtr<ID2D1HwndRenderTarget> target_;
    ComPtr<ID2D1SolidColorBrush> brush_;
    ComPtr<IDWriteTextFormat> title_, button_, body_, small_, small_right_, centered_;

    std::vector<Target> targets_;
    DWORD selected_ = 0;
    Phase phase_ = Phase::Idle;
    Progress progress_;
    Result result_;
    std::wstring notice_;
    Hit hover_, pressed_;
    bool open_ = false, hidden_ = false, copied_ = false;
    std::thread worker_;
};

} // namespace

int run_window(HINSTANCE instance) {
    const HRESULT com = CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);
    int code = 1;
    try {
        code = Window().run(instance);
    } catch (const std::exception& error) {
        MessageBoxW(nullptr, to_wide(error.what()).c_str(), L"RavenInjection", MB_ICONERROR);
    }
    if (SUCCEEDED(com)) CoUninitialize();
    return code;
}

} // namespace raven
