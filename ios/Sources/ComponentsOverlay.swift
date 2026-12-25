//
//  ComponentsOverlay.swift
//  tauri-plugin-system-components
//
//  The controller hosting native overlay components over the webview. It only
//  orchestrates — lifecycle (create / update / remove), optional glass-wrapping,
//  and anchoring. Each component's own rendering lives in its file under
//  `Components/`; the kind→builder mapping is `ComponentRegistry`.
//

import UIKit
import WebKit

/// Covers the host view but only claims touches landing on a managed
/// component — everything else falls through to the webview.
final class ComponentsPassthroughView: UIView {
    override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
        let hit = super.hitTest(point, with: event)
        return hit === self ? nil : hit
    }
}

/// A component placed inside the webview's `UIScrollView`, in document
/// coordinates (`document` anchor). It scrolls with the page natively — no
/// per-frame JS round trip — and `stickyTop` keeps it pinned below the top of
/// the visible area, recomputed on every `contentOffset` / `zoomScale` change
/// in the same layout pass, so it never lags behind the content.
///
/// Geometry is kept in CSS points and scaled by the zoom on every apply, so
/// the view stays on its DOM placeholder when the page is pinch-zoomed.
final class ScrollPin {
    weak var view: UIView?
    weak var scrollView: UIScrollView?
    var x: CGFloat
    var y: CGFloat
    var width: CGFloat
    var height: CGFloat
    /// Distance below the top of the visible area to stick at (CSS points).
    var stickyTop: CGFloat?
    /// Bottom edge of the containing block (document CSS points): like CSS
    /// sticky, the view stops sticking once its bottom reaches it.
    var stickyBottom: CGFloat?
    var observations: [NSKeyValueObservation] = []
    /// Bottom edge, in window points, of the native chrome covering the top of the
    /// screen (status bar, adaptive navigation bar). Sticky pins stay below it.
    var topChrome: () -> CGFloat = { 0 }

    init(view: UIView, scrollView: UIScrollView, props: ComponentPropsArgs?) {
        self.view = view
        self.scrollView = scrollView
        x = CGFloat(props?.x ?? 0)
        y = CGFloat(props?.y ?? 0)
        width = CGFloat(props?.width ?? 200)
        height = CGFloat(props?.height ?? 44)
        stickyTop = props?.stickyTop.map { CGFloat($0) }
        stickyBottom = props?.stickyBottom.map { CGFloat($0) }
    }

    func observe() {
        guard let scrollView else { return }
        observations = [
            scrollView.observe(\.contentOffset) { [weak self] _, _ in self?.apply() },
            scrollView.observe(\.zoomScale) { [weak self] _, _ in self?.apply() },
        ]
    }

    func merge(_ props: ComponentPropsArgs) {
        if let v = props.x { x = CGFloat(v) }
        if let v = props.y { y = CGFloat(v) }
        if let v = props.width { width = CGFloat(v) }
        if let v = props.height { height = CGFloat(v) }
        if let v = props.stickyTop { stickyTop = CGFloat(v) }
        if let v = props.stickyBottom { stickyBottom = CGFloat(v) }
    }

    func apply() {
        guard let view, let scrollView else { return }
        let zoom = scrollView.zoomScale
        var top = y
        if let stickyTop {
            // Below the content inset and below any native chrome over the webview.
            // The viewport's window position: bounds.origin, not .zero, which is the
            // content origin and moves with contentOffset.
            let chrome = topChrome() - (scrollView.window.map { scrollView.convert(scrollView.bounds.origin, to: $0).y } ?? 0)
            let covered = max(scrollView.adjustedContentInset.top, chrome)
            let visibleTop = (scrollView.contentOffset.y + covered) / zoom
            top = max(top, visibleTop + stickyTop)
            if let stickyBottom { top = max(y, min(top, stickyBottom - height)) }
        }
        UIView.performWithoutAnimation {
            view.frame = CGRect(x: x * zoom, y: top * zoom, width: width * zoom, height: height * zoom)
        }
    }

    func invalidate() {
        observations.forEach { $0.invalidate() }
        observations = []
    }
}

/// A glass capsule whose corner radius never exceeds half its height: a fixed
/// radius larger than that draws pointed, lens-shaped ends on short capsules.
final class GlassCapsuleView: UIVisualEffectView {
    /// `cornerRadius` prop; capped at half the height either way.
    var maxCornerRadius: CGFloat = 24

    override func layoutSubviews() {
        super.layoutSubviews()
        layer.cornerCurve = .continuous
        layer.cornerRadius = min(maxCornerRadius, bounds.height / 2)
    }
}

/// The glass effect for `glassStyle` (iOS 26), a material blur before that.
func makeGlassEffect(style: String?, tint: UIColor? = nil) -> UIVisualEffect {
    #if compiler(>=6.2)
    if #available(iOS 26.0, *) {
        let glass = UIGlassEffect(style: style == "clear" ? .clear : .regular)
        glass.tintColor = tint
        return glass
    }
    #endif
    return UIBlurEffect(style: style == "clear" ? .systemUltraThinMaterial : .systemMaterial)
}

final class ComponentsOverlayController: UIViewController {
    private var components: [String: (container: UIView, control: UIView, kind: String)] = [:]
    private var pins: [String: ScrollPin] = [:]
    /// See `ScrollPin.topChrome`. Set by the plugin.
    var topChrome: () -> CGFloat = { 0 }

    /// Re-place sticky pins after the top chrome changes without a scroll.
    func refreshPins() { pins.values.forEach { $0.apply() } }
    private weak var webViewRef: WKWebView?
    /// (id, event, on, value, detail)
    var onEvent: ((String, String, Bool?, Double?, String?) -> Void)?

    override func loadView() {
        let v = ComponentsPassthroughView()
        v.backgroundColor = .clear
        view = v
    }

    var isEmpty: Bool { components.isEmpty }

    // MARK: creation

    func create(_ args: CreateComponentArgs, webView: WKWebView?) {
        webViewRef = webView
        guard let container = build(args) else { return }

        let props = args.props
        let anchor = args.anchor ?? "topTrailing"
        if anchor == "document", let scrollView = webView?.scrollView {
            if args.below ?? false, let webView {
                // Under the page content, revealed through transparent DOM regions.
                webView.isOpaque = false
                webView.backgroundColor = .clear
                scrollView.backgroundColor = .clear
                scrollView.insertSubview(container, at: 0)
            } else {
                scrollView.addSubview(container)
            }
            let pin = ScrollPin(view: container, scrollView: scrollView, props: props)
            pin.topChrome = { [weak self] in self?.topChrome() ?? 0 }
            pin.observe()
            pin.apply()
            pins[args.id] = pin
        } else if args.below ?? false, let webView {
            // Below the webview: make the webview transparent so unpainted DOM
            // regions reveal the native view (barcode-scanner pattern).
            webView.isOpaque = false
            webView.backgroundColor = .clear
            webView.scrollView.backgroundColor = .clear
            if anchor == "absolute" {
                webView.scrollView.insertSubview(container, at: 0)
                placeByFrame(container, in: webView.scrollView, anchor: anchor, props: props)
            } else if let parent = webView.superview {
                parent.insertSubview(container, belowSubview: webView)
                placeByFrame(container, in: parent, anchor: anchor, props: props)
            }
        } else if anchor == "absolute" || anchor == "fill" {
            view.addSubview(container)
            placeByFrame(container, in: view, anchor: anchor, props: props)
        } else {
            container.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(container)
            activateAnchorConstraints(
                for: container, anchor: anchor,
                dx: CGFloat(args.dx ?? 0), dy: CGFloat(args.dy ?? 0),
                inset: props?.inset.map { CGFloat($0) })
            if let control = components[args.id]?.control {
                if let w = props?.width {
                    control.widthAnchor.constraint(equalToConstant: CGFloat(w)).isActive = true
                }
                if let h = props?.height {
                    control.heightAnchor.constraint(equalToConstant: CGFloat(h)).isActive = true
                }
            }
        }
    }

    /// Build a component's view (recursively for `container` children), glass-wrap
    /// it if asked, and register it by id so updates/removal can find it. Returns
    /// the (possibly wrapped) view to mount.
    @discardableResult
    private func build(_ args: CreateComponentArgs) -> UIView? {
        remove(id: args.id)
        let ctx = ComponentContext(
            emit: { [weak self] id, event, on, value, detail in
                self?.onEvent?(id, event, on, value, detail)
            },
            webView: webViewRef,
            makeChild: { [weak self] childArgs in self?.build(childArgs) }
        )
        guard let control = ComponentRegistry.make(args, ctx) else { return nil }
        var container = control
        if args.props?.glass ?? false {
            container = wrapInGlassCapsule(control, props: args.props)
        }
        components[args.id] = (container, control, args.kind)
        return container
    }

    /// Frame-based placement (UIKit coordinates match CSS: y from the top).
    private func placeByFrame(
        _ container: UIView, in parent: UIView, anchor: String, props: ComponentPropsArgs?
    ) {
        if anchor == "fill" {
            container.frame = parent.bounds
            container.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        } else {
            container.frame = CGRect(
                x: props?.x ?? 0,
                y: props?.y ?? 0,
                width: props?.width ?? 200,
                height: props?.height ?? 120
            )
        }
    }

    // MARK: updates

    func update(id: String, props: ComponentPropsArgs) -> Bool {
        guard let entry = components[id] else { return false }
        if let pin = pins[id] {
            // `document` anchor: geometry is in page coordinates; re-apply.
            pin.merge(props)
            pin.apply()
            ComponentRegistry.update(entry.control, kind: entry.kind, props: props)
            return true
        }
        // Geometry updates (DOM scroll/resize sync) act on the mounted view.
        if props.x != nil || props.y != nil || props.width != nil || props.height != nil {
            var frame = entry.container.frame
            if let w = props.width { frame.size.width = CGFloat(w) }
            if let h = props.height { frame.size.height = CGFloat(h) }
            if let x = props.x { frame.origin.x = CGFloat(x) }
            if let y = props.y { frame.origin.y = CGFloat(y) }
            entry.container.frame = frame
        }
        ComponentRegistry.update(entry.control, kind: entry.kind, props: props)
        return true
    }

    func remove(id: String) {
        pins.removeValue(forKey: id)?.invalidate()
        if let entry = components.removeValue(forKey: id) {
            entry.container.removeFromSuperview()
        }
    }

    // MARK: layout helpers

    private func wrapInGlassCapsule(_ control: UIView, props: ComponentPropsArgs?) -> UIView {
        let capsule = GlassCapsuleView(
            effect: makeGlassEffect(
                style: props?.glassStyle, tint: props?.tint.flatMap(ColorUtil.from(hex:))))
        if let radius = props?.cornerRadius { capsule.maxCornerRadius = CGFloat(radius) }
        let vTop = CGFloat(props?.padding?.top ?? 10)
        let vBottom = CGFloat(props?.padding?.bottom ?? 10)
        let side = CGFloat(props?.padding?.horizontal ?? 14)
        capsule.clipsToBounds = true
        control.translatesAutoresizingMaskIntoConstraints = false
        capsule.contentView.addSubview(control)
        // Thin controls (a progress bar is ~4 pt) are centred in a capsule at least
        // 44 pt tall, so every glass capsule has the same rounded ends.
        let fit = control.topAnchor.constraint(equalTo: capsule.contentView.topAnchor, constant: vTop)
        fit.priority = .defaultHigh
        // Centred between the two insets, so unequal top/bottom padding shifts it.
        let center = control.centerYAnchor.constraint(
            equalTo: capsule.contentView.centerYAnchor, constant: (vTop - vBottom) / 2)
        NSLayoutConstraint.activate([
            control.leadingAnchor.constraint(equalTo: capsule.contentView.leadingAnchor, constant: side),
            control.trailingAnchor.constraint(equalTo: capsule.contentView.trailingAnchor, constant: -side),
            center,
            control.topAnchor.constraint(greaterThanOrEqualTo: capsule.contentView.topAnchor, constant: vTop),
            control.bottomAnchor.constraint(lessThanOrEqualTo: capsule.contentView.bottomAnchor, constant: -vBottom),
            fit,
            capsule.heightAnchor.constraint(greaterThanOrEqualToConstant: CGFloat(props?.minHeight ?? 44)),
        ])
        return capsule
    }

    private func activateAnchorConstraints(
        for container: UIView, anchor: String, dx: CGFloat, dy: CGFloat, inset: CGFloat?
    ) {
        let guide = view.safeAreaLayoutGuide
        let margin: CGFloat = inset ?? 16
        var constraints: [NSLayoutConstraint] = []
        switch anchor {
        case "topLeading":
            constraints = [
                container.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: margin + dx),
                container.topAnchor.constraint(equalTo: guide.topAnchor, constant: margin + dy),
            ]
        case "bottomLeading":
            constraints = [
                container.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: margin + dx),
                container.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -(margin + dy)),
            ]
        case "bottomTrailing":
            constraints = [
                container.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -(margin + dx)),
                container.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -(margin + dy)),
            ]
        case "center":
            constraints = [
                container.centerXAnchor.constraint(equalTo: guide.centerXAnchor, constant: dx),
                container.centerYAnchor.constraint(equalTo: guide.centerYAnchor, constant: dy),
            ]
        // Edge-docked: span the cross-axis so a bottom/top bar fills the width
        // (and a side rail fills the height), letting its children lay out
        // across the edge instead of floating a content-sized blob at the
        // center. `inset` (margin) is the gap from the docked edge and the
        // side insets along it. `dx` nudges the whole bar horizontally (same
        // shift on both edges, so the width is unchanged); `dy` adjusts the gap
        // from the docked edge.
        case "bottom":
            constraints = [
                container.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: margin + dx),
                container.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -margin + dx),
                container.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -(margin + dy)),
            ]
        case "top":
            constraints = [
                container.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: margin + dx),
                container.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -margin + dx),
                container.topAnchor.constraint(equalTo: guide.topAnchor, constant: margin + dy),
            ]
        case "leading":
            constraints = [
                container.topAnchor.constraint(equalTo: guide.topAnchor, constant: margin),
                container.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -margin),
                container.leadingAnchor.constraint(equalTo: guide.leadingAnchor, constant: margin + dx),
            ]
        case "trailing":
            constraints = [
                container.topAnchor.constraint(equalTo: guide.topAnchor, constant: margin),
                container.bottomAnchor.constraint(equalTo: guide.bottomAnchor, constant: -margin),
                container.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -(margin + dx)),
            ]
        default:  // topTrailing
            constraints = [
                container.trailingAnchor.constraint(equalTo: guide.trailingAnchor, constant: -(margin + dx)),
                container.topAnchor.constraint(equalTo: guide.topAnchor, constant: margin + dy),
            ]
        }
        NSLayoutConstraint.activate(constraints)
    }
}
