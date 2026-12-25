//
//  SystemComponentsPlugin.swift
//  tauri-plugin-system-components
//
//  Mounts a native UITabBar (Liquid Glass on iOS 26) over the Tauri webview
//  and forwards tab selection to JS via the plugin event channel
//  (`addPluginListener('system-components', 'tabSelected', …)`).
//
//  Commands arrive on Tauri's ipc queue; all UIKit work hops to the main
//  queue (same pattern as the official plugins).
//

import Foundation
import Tauri
import UIKit
import WebKit

class TabItemArgs: Decodable {
    let id: String
    let title: String
    let sfSymbol: String?
    /// Bitmap icon as base64 (raw or data: URL) — e.g. a user avatar.
    /// Takes precedence over sfSymbol.
    let image: String?
    /// Clip the bitmap to a circle (avatar style).
    let circular: Bool?
    let badge: String?
}

/// The standalone account button beside the bar (Apple Music search-button
/// style). `image` (base64 / data URL) takes precedence over `sfSymbol`.
class AccessoryArgs: Decodable {
    let id: String
    let sfSymbol: String?
    let image: String?
    /// Label when it rides in the bar as an item, VoiceOver name otherwise; default "Account".
    let title: String?
    /// Diameter, points; default the bar's height.
    let size: Double?
    /// Gap from the bar, points; default 14.
    let gap: Double?
}

class ConfigureTabBarArgs: Decodable {
    let layout: String?
    let items: [TabItemArgs]
    let selectedId: String?
    /// Hex accent color — applied to the selected item via the bar appearance.
    let tint: String?
    /// Optional circular account button floated beside the bar.
    let accessory: AccessoryArgs?
    /// Overlay layout: "floating" (default) or "docked".
    let style: String?
    /// Overlay layout: spacing around the bar, in points.
    let padding: PaddingArgs?
    /// Overlay layout: "fill" | "centered" | "automatic".
    let itemPositioning: String?
    /// Overlay layout: item row height, points.
    let height: Double?
    /// Overlay layout: item width when centred, points.
    let itemWidth: Double?
    /// Overlay layout: gap between items, points.
    let itemSpacing: Double?
}

class PaddingArgs: Decodable {
    let top: Double?
    let bottom: Double?
    let horizontal: Double?
}

/// A sheet height: "half", "full", or a height in points.
enum DetentArg: Decodable {
    case named(String)
    case height(Double)

    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if let v = try? c.decode(Double.self) {
            self = .height(v)
        } else {
            self = .named(try c.decode(String.self))
        }
    }
}

class SetAppearanceArgs: Decodable {
    /// "light" | "dark" | "system"
    let appearance: String
}

class SelectTabArgs: Decodable {
    let id: String
}

class SetBadgeArgs: Decodable {
    let id: String
    let value: String?
}

class SheetOptionArgs: Decodable {
    let value: String
    let label: String
}

class SheetRowArgs: Decodable {
    let id: String
    /// header | action | text | textfield | toggle | datetime | select | submit.
    /// Defaults to `action` (or `header` when `header == true`, for back-compat).
    let kind: String?
    let label: String
    let detail: String?
    /// Bitmap (base64 / data URL) — e.g. the account avatar. Wins over `sfSymbol`.
    let image: String?
    let sfSymbol: String?
    let badge: String?
    let destructive: Bool?
    /// Back-compat: `header: true` is the same as `kind: "header"`.
    let header: Bool?
    // Form fields:
    let value: String?
    let on: Bool?
    let placeholder: String?
    let options: [SheetOptionArgs]?
}

class PresentSheetArgs: Decodable {
    let id: String
    let tint: String?
    let rows: [SheetRowArgs]
    /// "half" | "full" | height in points; default half + full.
    let detents: [DetentArg]?
    /// Drag handle; default true.
    let grabber: Bool?
    /// Top corner radius in points; default 24.
    let cornerRadius: Double?
    /// Swipe down / tap outside closes it; default true.
    let dismissible: Bool?
}

class DismissSheetArgs: Decodable {
    let id: String
}

class SystemComponentsPlugin: Plugin {
    private var overlay: TabBarOverlayController?
    private var adaptive: AdaptiveTabBarController?
    private var componentsOverlay: ComponentsOverlayController?
    private var webView: WKWebView?
    private var sheets: [String: SheetController] = [:]
    /// Restores the layout viewport WebKit shrinks for the input accessory bar
    /// and then forgets to give back. See KeyboardViewportGuard.
    private var keyboardGuard: KeyboardViewportGuard?
    private var safeAreaObserver: SafeAreaObserverView?

    @objc public override func load(webview: WKWebView) {
        self.webView = webview
        self.keyboardGuard = KeyboardViewportGuard(webView: webview)
        let observer = SafeAreaObserverView(frame: webview.bounds)
        observer.onChange = { [weak self] insets in
            self?.trigger("safeAreaChanged", data: Self.payload(insets))
        }
        webview.addSubview(observer)
        safeAreaObserver = observer
    }

    private static func payload(_ insets: UIEdgeInsets) -> JSObject {
        [
            "top": Double(insets.top), "right": Double(insets.right),
            "bottom": Double(insets.bottom), "left": Double(insets.left),
        ]
    }

    /// Forces every window light or dark (`.unspecified` follows the system):
    /// bars, components and sheets are UIKit views in those windows, and the
    /// webview's `prefers-color-scheme` follows its window too.
    @objc public func setAppearance(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(SetAppearanceArgs.self)
        let style: UIUserInterfaceStyle
        switch args.appearance {
        case "light": style = .light
        case "dark": style = .dark
        case "system": style = .unspecified
        default:
            invoke.reject("appearance must be light, dark or system")
            return
        }
        DispatchQueue.main.async {
            for scene in UIApplication.shared.connectedScenes {
                for window in (scene as? UIWindowScene)?.windows ?? [] {
                    window.overrideUserInterfaceStyle = style
                }
            }
            invoke.resolve()
        }
    }

    @objc public func getSafeAreaInsets(_ invoke: Invoke) {
        DispatchQueue.main.async { [weak self] in
            let insets = self?.webView?.window?.safeAreaInsets ?? self?.webView?.safeAreaInsets ?? .zero
            invoke.resolve(Self.payload(insets))
        }
    }

    @objc public func configureTabBar(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(ConfigureTabBarArgs.self)
        guard !args.items.isEmpty else {
            invoke.reject("configureTabBar requires at least one item")
            return
        }
        guard args.layout != "adaptive" || (args.items.count <= 5 && args.accessory == nil) else {
            invoke.reject("adaptive layout supports up to five tabs; use navigation buttons instead of accessory")
            return
        }
        guard Set(args.items.map(\.id)).count == args.items.count else {
            invoke.reject("tab ids must be unique")
            return
        }
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard let host = self.manager.viewController else {
                invoke.reject("host view controller unavailable")
                return
            }
            if args.layout == "adaptive" {
                if let overlay = self.overlay { self.unmount(overlay); self.overlay = nil }
                let controller = self.adaptive ?? self.mountAdaptive(on: host)
                controller.apply(args, webView: self.webView)
                invoke.resolve()
                return
            }
            if let adaptive = self.adaptive {
                self.unmount(adaptive)
                self.adaptive = nil
                self.componentsOverlay?.refreshPins()
            }
            // Idempotent: reconfiguring updates the mounted bar in place.
            let overlay = self.overlay ?? self.mount(on: host)
            overlay.setDocked(args.style == "docked")
            overlay.applyLayout(
                top: args.padding?.top, bottom: args.padding?.bottom,
                horizontal: args.padding?.horizontal, itemPositioning: args.itemPositioning,
                height: args.height, itemWidth: args.itemWidth, itemSpacing: args.itemSpacing)
            overlay.apply(items: args.items, selectedId: args.selectedId)
            overlay.applyTint(args.tint.flatMap(ColorUtil.from(hex:)))
            if let acc = args.accessory {
                // Avatar aspect-filled to a square; the round button clips it.
                let image = acc.image.flatMap(ImageUtil.decode).map {
                    ImageUtil.icon($0, side: 50, circular: false)
                }
                overlay.setAccessory(
                    id: acc.id, image: image, sfSymbol: acc.sfSymbol, title: acc.title,
                    size: acc.size.map { CGFloat($0) }, gap: acc.gap.map { CGFloat($0) })
            } else {
                overlay.setAccessory(id: nil, image: nil, sfSymbol: nil)
            }
            invoke.resolve()
        }
    }

    @objc public func removeTabBar(_ invoke: Invoke) {
        DispatchQueue.main.async { [weak self] in
            if let adaptive = self?.adaptive {
                self?.unmount(adaptive)
                self?.adaptive = nil
                self?.componentsOverlay?.refreshPins()
            }
            if let overlay = self?.overlay {
                overlay.willMove(toParent: nil)
                overlay.view.removeFromSuperview()
                overlay.removeFromParent()
                self?.overlay = nil
            }
            invoke.resolve()
        }
    }

    @objc public func showTabBar(_ invoke: Invoke) {
        setHidden(false, invoke)
    }

    @objc public func hideTabBar(_ invoke: Invoke) {
        setHidden(true, invoke)
    }

    @objc public func selectTab(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(SelectTabArgs.self)
        DispatchQueue.main.async { [weak self] in
            if let adaptive = self?.adaptive {
                if adaptive.select(id: args.id) { invoke.resolve() }
                else { invoke.reject("unknown tab id: \(args.id)") }
                return
            }
            guard let overlay = self?.overlay else {
                invoke.reject("tab bar is not configured")
                return
            }
            if overlay.select(id: args.id) {
                invoke.resolve()
            } else {
                invoke.reject("unknown tab id: \(args.id)")
            }
        }
    }

    @objc public func setBadge(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(SetBadgeArgs.self)
        DispatchQueue.main.async { [weak self] in
            if let adaptive = self?.adaptive {
                if adaptive.setBadge(id: args.id, value: args.value) { invoke.resolve() }
                else { invoke.reject("unknown tab id: \(args.id)") }
                return
            }
            guard let overlay = self?.overlay else {
                invoke.reject("tab bar is not configured")
                return
            }
            if overlay.setBadge(id: args.id, value: args.value) {
                invoke.resolve()
            } else {
                invoke.reject("unknown tab id: \(args.id)")
            }
        }
    }

    @objc public func createComponent(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(CreateComponentArgs.self)
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard let host = self.manager.viewController else {
                invoke.reject("host view controller unavailable")
                return
            }
            if Self.hasNestedNavigation(args.children) {
                invoke.reject("navigation placement is only supported on top-level components, not children")
                return
            }
            if let placement = args.navigation {
                guard args.kind == "button", ["leading", "trailing"].contains(placement), let adaptive = self.adaptive else {
                    invoke.reject("navigation placement requires a button and adaptive tab layout")
                    return
                }
                self.componentsOverlay?.remove(id: args.id)
                adaptive.createButton(args)
                invoke.resolve()
                return
            }
            self.adaptive?.removeButton(id: args.id)
            let overlay = self.componentsOverlay ?? self.mountComponents(on: host)
            overlay.create(args, webView: self.webView)
            invoke.resolve()
        }
    }

    @objc public func updateComponent(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(UpdateComponentArgs.self)
        DispatchQueue.main.async { [weak self] in
            if self?.adaptive?.updateButton(id: args.id, props: args.props) == true { invoke.resolve(); return }
            guard let overlay = self?.componentsOverlay, overlay.update(id: args.id, props: args.props)
            else {
                invoke.reject("unknown component: \(args.id)")
                return
            }
            invoke.resolve()
        }
    }

    @objc public func updateComponents(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(UpdateComponentsArgs.self)
        DispatchQueue.main.async { [weak self] in
            for item in args.components {
                if self?.adaptive?.updateButton(id: item.id, props: item.props) != true {
                    _ = self?.componentsOverlay?.update(id: item.id, props: item.props)
                }
            }
            invoke.resolve()
        }
    }

    @objc public func removeComponent(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(RemoveComponentArgs.self)
        DispatchQueue.main.async { [weak self] in
            self?.adaptive?.removeButton(id: args.id)
            self?.componentsOverlay?.remove(id: args.id)
            invoke.resolve()
        }
    }

    @objc public func getTabBarInsets(_ invoke: Invoke) {
        DispatchQueue.main.async { [weak self] in
            let bottom = self?.adaptive?.bottomInset ?? self?.overlay?.bottomInset ?? 0
            invoke.resolve(["bottom": Double(bottom)])
        }
    }

    /// Whether real Liquid Glass (`UIGlassEffect`) is available: an iOS-26 SDK
    /// build (`compiler(>=6.2)`) running on iOS 26+. Below that the glass
    /// components fall back to a material blur, so callers gate the native
    /// glass tab bar on this rather than sniffing the (WebKit-frozen) UA string.
    @objc public func isGlassSupported(_ invoke: Invoke) {
        var supported = false
        #if compiler(>=6.2)
            if #available(iOS 26.0, *) { supported = true }
        #endif
        invoke.resolve(["supported": supported, "fallback": !supported])
    }

    @objc public func presentSheet(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(PresentSheetArgs.self)
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard let host = self.manager.viewController else {
                invoke.reject("host view controller unavailable")
                return
            }
            let tintColor = args.tint.flatMap(ColorUtil.from(hex:))
            let mappedRows: [SheetRow] = args.rows.map { r in
                let kind: SheetRowKind =
                    r.header == true
                    ? .header : (r.kind.flatMap(SheetRowKind.init(rawValue:)) ?? .action)
                let image = r.image.flatMap(ImageUtil.decode).map {
                    ImageUtil.icon($0, side: kind == .header ? 40 : 24, circular: true)
                }
                return SheetRow(
                    id: r.id, kind: kind, label: r.label, detail: r.detail, image: image,
                    sfSymbol: r.sfSymbol, badge: r.badge, destructive: r.destructive ?? false,
                    value: r.value, on: r.on ?? false, placeholder: r.placeholder,
                    options: (r.options ?? []).map { SheetOption(value: $0.value, label: $0.label) })
            }
            let sheetId = args.id

            // Already on screen with this id → swap content in place (no
            // dismiss→present race/flicker) and we're done.
            if let existing = self.sheets[sheetId], existing.presentingViewController != nil {
                existing.update(rows: mappedRows, tint: tintColor)
                Self.applyPresentation(to: existing, args, host: host)
                invoke.resolve()
                return
            }

            let sheet = SheetController()
            sheet.tint = tintColor
            sheet.rows = mappedRows
            sheet.onSelect = { [weak self] rowId in
                self?.trigger("sheetRow", data: ["sheetId": sheetId, "rowId": rowId])
            }
            sheet.onField = { [weak self] rowId, value in
                self?.trigger(
                    "sheetField", data: ["sheetId": sheetId, "rowId": rowId, "value": value])
            }
            sheet.onSubmit = { [weak self] rowId, values in
                let json =
                    (try? JSONSerialization.data(withJSONObject: values)).flatMap {
                        String(data: $0, encoding: .utf8)
                    } ?? "{}"
                self?.trigger(
                    "sheetSubmit", data: ["sheetId": sheetId, "rowId": rowId, "values": json])
            }
            sheet.onDismissed = { [weak self] in
                self?.trigger("sheetDismissed", data: ["sheetId": sheetId])
                self?.sheets[sheetId] = nil
            }
            Self.applyPresentation(to: sheet, args, host: host)
            // Drop any stale controller stored under this id that never made it
            // on screen, then register the new one.
            self.sheets[sheetId]?.dismiss(animated: false)
            self.sheets[sheetId] = sheet

            // Sequence the presentation behind any in-flight modal transition.
            // iOS silently drops a present that overlaps another present/dismiss,
            // so a caller swapping one native sheet for another (dismiss A +
            // present B in the same turn) would otherwise have to time an
            // arbitrary delay. Instead we wait for the host to settle: ride out
            // an animating transition via its coordinator; if one of OUR sheets
            // is still up, dismiss it and swap; if a modal we DON'T own is up
            // (system alert, share sheet, permission prompt, …) leave it and
            // present above it. Attempt-capped so a stuck modal can't loop.
            func present(from presenter: UIViewController) {
                presenter.present(sheet, animated: true) {
                    sheet.presentationController?.delegate = sheet
                }
            }
            func presentWhenClear(_ attempt: Int) {
                if attempt >= 10 {
                    present(from: host)
                    return
                }
                if let coordinator = host.transitionCoordinator {
                    coordinator.animate(alongsideTransition: nil) { _ in
                        presentWhenClear(attempt + 1)
                    }
                    return
                }
                // Walk to the topmost presented controller.
                var top: UIViewController = host
                while let next = top.presentedViewController { top = next }
                if top === host {
                    present(from: host)
                } else if self.sheets.values.contains(where: { $0 === top }) {
                    // Our own sheet — dismiss it, then swap in the new one.
                    top.dismiss(animated: true) { presentWhenClear(attempt + 1) }
                } else {
                    // A modal we don't own — never force-dismiss it; stack above.
                    present(from: top)
                }
            }
            presentWhenClear(0)
            invoke.resolve()
        }
    }

    /// Detents, grabber, corner radius and dismissibility; animated on a sheet
    /// already on screen. Sheet presentation options are iOS 15+ (iOS 14 shows
    /// a plain modal).
    private static func applyPresentation(
        to sheet: UIViewController, _ args: PresentSheetArgs, host: UIViewController
    ) {
        sheet.isModalInPresentation = !(args.dismissible ?? true)
        guard #available(iOS 15.0, *), let pres = sheet.sheetPresentationController else { return }
        let screen = host.view.window?.bounds.height ?? UIScreen.main.bounds.height
        // (approximate height for ordering, dedup key, detent): UIKit wants them
        // smallest first.
        let entries: [(CGFloat, String, UISheetPresentationController.Detent)] =
            (args.detents ?? [.named("half"), .named("full")]).compactMap {
                switch $0 {
                case .named("half"): return (screen / 2, "half", .medium())
                case .named("full"): return (screen, "full", .large())
                case .named: return nil
                case .height(let h):
                    guard h.isFinite, h > 0 else { return nil }
                    let height = CGFloat(h)
                    if #available(iOS 16.0, *) {
                        return (
                            min(height, screen), "height-\(h)",
                            .custom(identifier: .init("height-\(h)")) { context in
                                min(height, context.maximumDetentValue)
                            }
                        )
                    }
                    // iOS 15: no custom heights; round to the nearest named one.
                    return height < screen * 0.75 ? (screen / 2, "half", .medium()) : (screen, "full", .large())
                }
            }
        var seen = Set<String>()
        let detents = entries.sorted { $0.0 < $1.0 }
            .filter { seen.insert($0.1).inserted }
            .map(\.2)
        let apply = {
            pres.detents = detents.isEmpty ? [.medium(), .large()] : detents
            pres.prefersGrabberVisible = args.grabber ?? true
            pres.preferredCornerRadius = CGFloat(args.cornerRadius ?? 24)
        }
        if sheet.presentingViewController != nil { pres.animateChanges(apply) } else { apply() }
    }

    @objc public func dismissSheet(_ invoke: Invoke) throws {
        let args = try invoke.parseArgs(DismissSheetArgs.self)
        DispatchQueue.main.async { [weak self] in
            if let sheet = self?.sheets[args.id] {
                sheet.dismiss(animated: true)
                self?.sheets[args.id] = nil
            }
            invoke.resolve()
        }
    }

    private func setHidden(_ hidden: Bool, _ invoke: Invoke) {
        DispatchQueue.main.async { [weak self] in
            if let adaptive = self?.adaptive {
                adaptive.setChromeHidden(hidden)
                self?.componentsOverlay?.refreshPins()
                invoke.resolve()
                return
            }
            guard let overlay = self?.overlay else {
                invoke.reject("tab bar is not configured")
                return
            }
            UIView.transition(
                with: overlay.view, duration: 0.25, options: .transitionCrossDissolve
            ) {
                overlay.setBarHidden(hidden)
            }
            invoke.resolve()
        }
    }

    /// Whether any descendant asks for a navigation-bar placement. Only top-level
    /// buttons can go in the navigation bar; a container child would silently
    /// stay in the container otherwise.
    private static func hasNestedNavigation(_ children: [CreateComponentArgs]?) -> Bool {
        (children ?? []).contains { $0.navigation != nil || hasNestedNavigation($0.children) }
    }

    private func unmount(_ controller: UIViewController) {
        controller.willMove(toParent: nil)
        controller.view.removeFromSuperview()
        controller.removeFromParent()
    }

    private func mountAdaptive(on host: UIViewController) -> AdaptiveTabBarController {
        let controller = AdaptiveTabBarController()
        controller.onSelect = { [weak self] id in self?.trigger("tabSelected", data: ["id": id]) }
        controller.onClick = { [weak self] id in self?.trigger("componentEvent", data: ["id": id, "event": "click"]) }
        controller.onMenuSelect = { [weak self] id, item in
            self?.trigger("componentEvent", data: ["id": id, "event": "select", "detail": item])
        }
        controller.onLayout = { [weak self] insets in
            self?.componentsOverlay?.refreshPins()
            var data: JSObject = [:]
            for (edge, value) in insets { data[edge] = value }
            self?.trigger("tabBarLayoutChanged", data: data)
        }
        controller.mount(on: host)
        adaptive = controller
        return controller
    }

    /// Adds the overlay as a child VC of the webview's host VC. The overlay's
    /// root view is a touch-passthrough covering the host view, so the bar
    /// tracks rotation/safe-area while the webview stays interactive.
    private func mount(on host: UIViewController) -> TabBarOverlayController {
        let overlay = TabBarOverlayController()
        overlay.onSelect = { [weak self] id in
            self?.trigger("tabSelected", data: ["id": id])
        }
        host.addChild(overlay)
        overlay.view.translatesAutoresizingMaskIntoConstraints = false
        host.view.addSubview(overlay.view)
        NSLayoutConstraint.activate([
            overlay.view.leadingAnchor.constraint(equalTo: host.view.leadingAnchor),
            overlay.view.trailingAnchor.constraint(equalTo: host.view.trailingAnchor),
            overlay.view.topAnchor.constraint(equalTo: host.view.topAnchor),
            overlay.view.bottomAnchor.constraint(equalTo: host.view.bottomAnchor),
        ])
        overlay.didMove(toParent: host)
        self.overlay = overlay
        return overlay
    }

    /// Adds the components overlay as a child VC of the webview's host VC,
    /// same pattern as the tab bar.
    private func mountComponents(on host: UIViewController) -> ComponentsOverlayController {
        let overlay = ComponentsOverlayController()
        overlay.onEvent = { [weak self] id, event, on, value, detail in
            var data: JSObject = ["id": id, "event": event]
            if let on { data["on"] = on }
            if let value { data["value"] = value }
            if let detail { data["detail"] = detail }
            self?.trigger("componentEvent", data: data)
        }
        host.addChild(overlay)
        overlay.view.translatesAutoresizingMaskIntoConstraints = false
        host.view.addSubview(overlay.view)
        NSLayoutConstraint.activate([
            overlay.view.leadingAnchor.constraint(equalTo: host.view.leadingAnchor),
            overlay.view.trailingAnchor.constraint(equalTo: host.view.trailingAnchor),
            overlay.view.topAnchor.constraint(equalTo: host.view.topAnchor),
            overlay.view.bottomAnchor.constraint(equalTo: host.view.bottomAnchor),
        ])
        overlay.didMove(toParent: host)
        overlay.topChrome = { [weak self] in
            let safe = self?.webView?.window?.safeAreaInsets.top ?? 0
            return max(safe, self?.adaptive?.topInset ?? 0)
        }
        self.componentsOverlay = overlay
        return overlay
    }
}

// Public, or newer Swift (Xcode 27) keeps the symbol local and the app fails to link.
@_cdecl("init_plugin_system_components")
public func initPlugin() -> Plugin {
    return SystemComponentsPlugin()
}
