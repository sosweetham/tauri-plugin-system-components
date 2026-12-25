//
//  TabBarOverlay.swift
//  tauri-plugin-system-components
//
//  A UITabBar floated over the Tauri WKWebView as a child view controller of
//  the host VC. The bar is the official Apple component: when the app is
//  built with Xcode 26 against the iOS 26 SDK it adopts Liquid Glass
//  automatically and refracts the web content rendered behind it. On older
//  SDKs/devices the same bar renders the classic translucent look.
//

import UIKit

/// Root view of the overlay controller: covers the whole host view so the
/// tab bar can pin to the real screen bottom, but only claims touches that
/// land on the bar itself — everything else falls through to the webview.
final class PassthroughView: UIView {
    weak var interactiveView: UIView?
    /// The standalone account button beside the bar, if any — also interactive.
    weak var accessory: UIView?

    override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
        guard let hit = super.hitTest(point, with: event) else { return nil }
        if let bar = interactiveView, !bar.isHidden, hit === bar || hit.isDescendant(of: bar) {
            return hit
        }
        if let acc = accessory, !acc.isHidden, hit === acc || hit.isDescendant(of: acc) {
            return hit
        }
        return nil
    }
}

final class TabBarOverlayController: UIViewController, UITabBarDelegate {
    let tabBar = UITabBar()
    /// The `style: "docked"` bar, shown instead of `tabBar` while `docked`.
    let dockedBar = DockedTabBar()
    private(set) var docked = false
    /// Hidden via hideTabBar; kept across style switches.
    private var barHidden = false

    /// The bar currently shown for the active style.
    var barView: UIView { docked ? dockedBar : tabBar }
    private(set) var ids: [String] = []
    var onSelect: ((String) -> Void)?

    /// The bar's trailing edge — pinned to the screen edge normally, or to the
    /// account button's leading edge when an accessory is mounted (so the bar
    /// shrinks to leave room beside it, à la Apple Music's search button).
    private var trailingFull: NSLayoutConstraint!
    private var leadingC: NSLayoutConstraint!
    private var bottomC: NSLayoutConstraint!
    /// Floating capsule: extra gap from the sides (the accessory keeps its own margin).
    private var floatingHorizontal: CGFloat = 0
    private var trailingToAccessory: NSLayoutConstraint?
    private var accessoryButton: UIButton?
    private(set) var accessoryId: String?

    /// Latest tabs + selection, retained so the bar can be rebuilt when the
    /// accessory changes. The classic iOS < 26 bar has no floating side button,
    /// so the account folds in as a trailing tab — `rebuild()` appends it from
    /// these plus `accessoryImage`/`accessorySymbol`.
    private var tabItems: [TabItemArgs] = []
    private var storedSelectedId: String?
    private var accessoryImage: UIImage?
    private var accessorySymbol: String?
    private var accessoryTitle = TabBarOverlayController.defaultAccessoryTitle

    /// True unless this is an iOS 26 SDK build running on iOS 26+. Only there
    /// does the system tab bar render as a floating Liquid Glass pill; otherwise
    /// it's the classic full-width bottom bar, so we render it edge-to-edge and
    /// fold the account into a trailing tab instead of a floating side button.
    private var usesClassicBar: Bool {
        #if compiler(>=6.2)
            if #available(iOS 26.0, *) { return false }
        #endif
        return true
    }

    /// The account accessory rides as a trailing item instead of a floating
    /// button: on the classic bar, and on the docked bar.
    private var foldsAccessory: Bool { usesClassicBar || docked }

    /// The accessory's size and vertical placement are derived from the bar's
    /// live geometry (see `updateAccessoryGeometry`), so they are held here and
    /// refreshed on every layout pass rather than frozen at mount time.
    private var accessoryWidth: NSLayoutConstraint?
    private var accessoryHeight: NSLayoutConstraint?
    private var accessoryCenterY: NSLayoutConstraint?

    /// The accessory's name when `accessory.title` is unset.
    static let defaultAccessoryTitle = "Account"
    /// Avatar diameter, in points.
    private static let accessorySide: CGFloat = 50
    /// Gap between the avatar's trailing edge and the safe-area edge.
    private static let accessoryEdgeMargin: CGFloat = 16
    /// Gap between the bar's trailing edge and the avatar's leading edge.
    private static let accessoryGap: CGFloat = 14

    /// The bar's *visible* content-row height — its frame height minus the
    /// home-indicator inset it self-extends under. This is the height of the
    /// glass pill the user sees, so the accessory matches it to read as a
    /// sibling, and the icon row is centered within it.
    private var barContentHeight: CGFloat {
        let h = tabBar.bounds.height - tabBar.safeAreaInsets.bottom
        return h > 1 ? h : Self.accessorySide
    }

    override func loadView() {
        let passthrough = PassthroughView()
        passthrough.interactiveView = tabBar
        passthrough.backgroundColor = .clear
        view = passthrough
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        tabBar.delegate = self
        tabBar.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(tabBar)
        trailingFull = tabBar.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        leadingC = tabBar.leadingAnchor.constraint(equalTo: view.leadingAnchor)
        // UITabBar self-extends its background under the home indicator
        // when pinned to the physical bottom edge.
        bottomC = tabBar.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        NSLayoutConstraint.activate([leadingC, trailingFull, bottomC])
        dockedBar.isHidden = true
        dockedBar.translatesAutoresizingMaskIntoConstraints = false
        dockedBar.onSelect = { [weak self] index in
            guard let self, index < self.ids.count else { return }
            let id = self.ids[index]
            // The folded-in account item opens something; it never takes the selection.
            if id != self.accessoryId { self.dockedBar.select(index) }
            self.onSelect?(id)
        }
        view.addSubview(dockedBar)
        NSLayoutConstraint.activate([
            dockedBar.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            dockedBar.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            dockedBar.bottomAnchor.constraint(equalTo: view.bottomAnchor),
        ])
    }

    /// Switches between the floating bar (`tabBar`) and the docked bar. Call
    /// before `apply` / `setAccessory`, which build the items for the style.
    func setDocked(_ value: Bool) {
        guard value != docked else { return }
        docked = value
        refreshVisibility()
    }

    /// `padding` and `itemPositioning` for both styles (nil keeps the default).
    func applyLayout(
        top: Double?, bottom: Double?, horizontal: Double?, itemPositioning: String?,
        height: Double? = nil, itemWidth: Double? = nil, itemSpacing: Double? = nil
    ) {
        // UITabBar: 0 means "system default" for both.
        tabBar.itemWidth = CGFloat(itemWidth ?? 0)
        tabBar.itemSpacing = CGFloat(itemSpacing ?? 0)
        floatingHorizontal = CGFloat(horizontal ?? 0)
        leadingC.constant = floatingHorizontal
        trailingFull.constant = -floatingHorizontal
        bottomC.constant = -CGFloat(bottom ?? 0)
        switch itemPositioning {
        case "fill": tabBar.itemPositioning = .fill
        case "centered": tabBar.itemPositioning = .centered
        default: tabBar.itemPositioning = .automatic
        }
        dockedBar.setLayout(
            top: CGFloat(top ?? 0), bottom: CGFloat(bottom ?? 0),
            horizontal: CGFloat(horizontal ?? 0), positioning: itemPositioning,
            height: height.map { CGFloat($0) }, itemWidth: itemWidth.map { CGFloat($0) },
            itemSpacing: itemSpacing.map { CGFloat($0) })
        view.setNeedsLayout()
    }

    /// hideTabBar / showTabBar.
    func setBarHidden(_ hidden: Bool) {
        barHidden = hidden
        refreshVisibility()
    }

    private func refreshVisibility() {
        tabBar.isHidden = barHidden || docked
        dockedBar.isHidden = barHidden || !docked
        accessoryButton?.isHidden = barHidden
        (view as? PassthroughView)?.interactiveView = barView
        view.setNeedsLayout()
    }

    /// Tints the selected item via the bar's appearance (preserving the iOS 26
    /// glass background) — plain `tintColor` is ignored by the glass selection
    /// pill, so the accent has to ride on the appearance's selected colors.
    func applyTint(_ color: UIColor?) {
        dockedBar.accent = color
        tabBar.tintColor = color
        let appearance = tabBar.standardAppearance
        // Classic iOS < 26 bar: a standalone UITabBar renders transparent at the
        // scroll edge, so on a dark page the icons look like they float with no
        // bar and the tap target is unclear. Give it the standard translucent
        // system background so it reads as a normal full-width tab bar. On iOS 26
        // we leave the appearance untouched so the Liquid Glass background stays.
        if usesClassicBar {
            appearance.configureWithDefaultBackground()
        }
        if let color {
            for items in [
                appearance.stackedLayoutAppearance,
                appearance.inlineLayoutAppearance,
                appearance.compactInlineLayoutAppearance,
            ] {
                items.selected.iconColor = color
                items.selected.titleTextAttributes = [.foregroundColor: color]
            }
        }
        tabBar.standardAppearance = appearance
        if #available(iOS 15.0, *) {
            tabBar.scrollEdgeAppearance = appearance
        }
    }

    /// Mounts (or, with `id == nil`, removes) the circular account button beside
    /// the bar. The avatar fills the circle; with no image, an SF Symbol over a
    /// glass disc. Taps report through `onSelect(id)` — the same channel as
    /// tabs — so the web app opens its account menu.
    /// `accessory.size` / `accessory.gap` overrides (nil = derived / default).
    private var accessorySizeOverride: CGFloat?
    private var accessoryGapOverride: CGFloat?

    func setAccessory(
        id: String?, image: UIImage?, sfSymbol: String?, title: String? = nil,
        size: CGFloat? = nil, gap: CGFloat? = nil
    ) {
        accessorySizeOverride = size
        accessoryGapOverride = gap
        accessoryId = id
        accessoryImage = image
        accessorySymbol = sfSymbol
        accessoryTitle = title ?? Self.defaultAccessoryTitle
        // Tear down any existing floating (glass-era) button + bar shrink.
        trailingToAccessory?.isActive = false
        trailingToAccessory = nil
        accessoryButton?.removeFromSuperview()
        accessoryButton = nil
        accessoryWidth = nil
        accessoryHeight = nil
        accessoryCenterY = nil
        (view as? PassthroughView)?.accessory = nil
        trailingFull.isActive = true

        // Classic iOS < 26 bar and the docked bar: no floating side button — the
        // account rides as a trailing tab (rebuilt here) and the bar stays full-width.
        if foldsAccessory {
            rebuild()
            return
        }
        guard let id else { return }

        let side = size ?? Self.accessorySide
        let button = UIButton(type: .custom)
        button.translatesAutoresizingMaskIntoConstraints = false
        button.clipsToBounds = true
        button.layer.cornerRadius = side / 2
        if let image {
            button.setImage(image, for: .normal)
            button.imageView?.contentMode = .scaleAspectFill
            button.contentHorizontalAlignment = .fill
            button.contentVerticalAlignment = .fill
        } else {
            let effect: UIVisualEffect = {
                // UIGlassEffect ships in the iOS 26 SDK (Xcode 26 / Swift 6.2);
                // compile it out on older SDKs that lack the symbol.
                #if compiler(>=6.2)
                if #available(iOS 26.0, *) { return UIGlassEffect() }
                #endif
                return UIBlurEffect(style: .systemMaterial)
            }()
            let disc = UIVisualEffectView(effect: effect)
            disc.isUserInteractionEnabled = false
            disc.translatesAutoresizingMaskIntoConstraints = false
            button.insertSubview(disc, at: 0)
            NSLayoutConstraint.activate([
                disc.leadingAnchor.constraint(equalTo: button.leadingAnchor),
                disc.trailingAnchor.constraint(equalTo: button.trailingAnchor),
                disc.topAnchor.constraint(equalTo: button.topAnchor),
                disc.bottomAnchor.constraint(equalTo: button.bottomAnchor),
            ])
            let conf = UIImage.SymbolConfiguration(pointSize: side * 0.46, weight: .regular)
            button.setImage(
                UIImage(systemName: sfSymbol ?? "person.crop.circle.fill", withConfiguration: conf),
                for: .normal)
            button.tintColor = .label
        }
        button.accessibilityLabel = accessoryTitle
        button.addAction(UIAction { [weak self] _ in self?.onSelect?(id) }, for: .touchUpInside)
        view.addSubview(button)
        let guide = view.safeAreaLayoutGuide
        // Align the avatar to the bar's *content row* via the bar's own safe-area
        // layout guide: the guide excludes the home-indicator strip the bar
        // self-extends under, so its center is the glass-pill center. Centre the
        // avatar on that. The width/height constants are seeded from `side` and
        // refined in `updateAccessoryGeometry` once the bar reports a real frame,
        // so the avatar tracks the live content-row height across devices,
        // orientations, and SDK metric changes rather than freezing at 50pt.
        let barGuide = tabBar.safeAreaLayoutGuide
        let heightC = button.heightAnchor.constraint(equalToConstant: side)
        let widthC = button.widthAnchor.constraint(equalToConstant: side)
        let centerYC = button.centerYAnchor.constraint(equalTo: barGuide.centerYAnchor)
        NSLayoutConstraint.activate([
            widthC,
            heightC,
            button.trailingAnchor.constraint(
                equalTo: guide.trailingAnchor, constant: -Self.accessoryEdgeMargin),
            centerYC,
        ])
        accessoryWidth = widthC
        accessoryHeight = heightC
        accessoryCenterY = centerYC
        // Shrink the bar so the button sits beside it, with a gap between them.
        trailingFull.isActive = false
        let shrink = tabBar.trailingAnchor.constraint(
            equalTo: button.leadingAnchor, constant: -(gap ?? Self.accessoryGap))
        shrink.isActive = true
        trailingToAccessory = shrink
        accessoryButton = button
        (view as? PassthroughView)?.accessory = button
        // Hidden with hideTabBar and then reconfigured: the new button stays hidden too.
        refreshVisibility()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        updateAccessoryGeometry()
    }

    /// Match the accessory button to the bar's live content-row geometry: a
    /// circle the same height as the visible glass pill, vertically centered on
    /// the bar's icon row. Anchoring to `tabBar.topAnchor` plus half the content
    /// height lands on that row's center regardless of the home-indicator inset
    /// the bar extends under — which is why this replaces the old hardcoded
    /// `-24.5` offset that only held for one device metric.
    private func updateAccessoryGeometry() {
        guard let button = accessoryButton, button.bounds.height > 1 else { return }
        // Drive the avatar's size from the bar's live content-row height (the
        // visible glass-pill height) so it reads as an equal-height sibling on
        // every device metric, instead of staying frozen at the seed `side`.
        let side = accessorySizeOverride ?? barContentHeight
        if let widthC = accessoryWidth, widthC.constant != side { widthC.constant = side }
        if let heightC = accessoryHeight, heightC.constant != side { heightC.constant = side }
        // Keep the avatar perfectly circular as that height resolves.
        button.layer.cornerRadius = button.bounds.height / 2
        NSLog(
            "[pendi-nav][native] TabBarOverlay geometry barFrame=%@ barSafeBottom=%.1f avatar=%@",
            NSCoder.string(for: tabBar.frame), tabBar.safeAreaInsets.bottom,
            NSCoder.string(for: button.frame))
    }

    /// Side of bitmap tab icons (avatars), in points.
    private static let imageSide: CGFloat = 26

    func apply(items: [TabItemArgs], selectedId: String?) {
        tabItems = items
        storedSelectedId = selectedId ?? items.first?.id
        rebuild()
    }

    /// (Re)build the bar's items from the retained `tabItems`. On the classic
    /// iOS < 26 bar the account accessory is appended as a trailing tab (there's
    /// no floating side button there); `ids` stays aligned with the items so
    /// selection, tap mapping and badges cover the account entry too.
    private func rebuild() {
        ids = tabItems.map { $0.id }
        var barItems = tabItems.enumerated().map { index, item -> UITabBarItem in
            var image: UIImage?
            if let b64 = item.image, let decoded = ImageUtil.decode(b64) {
                image = ImageUtil.icon(
                    decoded,
                    side: Self.imageSide,
                    circular: item.circular ?? false
                )
            } else if let symbol = item.sfSymbol {
                image = UIImage(systemName: symbol)
            }
            let barItem = UITabBarItem(title: item.title, image: image, tag: index)
            barItem.badgeValue = item.badge
            return barItem
        }
        // Classic bar (iOS < 26) and docked bar: fold the accessory in as a trailing
        // tab. Its image wins over the symbol and is clipped to a circle, like the
        // floating button; with neither, a line glyph that matches the other tabs.
        if foldsAccessory, let accId = accessoryId {
            let image =
                accessoryImage.map { ImageUtil.icon($0, side: Self.imageSide, circular: true) }
                ?? UIImage(systemName: accessorySymbol ?? "person.crop.circle")
            barItems.append(UITabBarItem(title: accessoryTitle, image: image, tag: barItems.count))
            ids.append(accId)
        }
        dockedBar.setItems(
            barItems.enumerated().map { index, item in
                DockedTabBar.Item(
                    title: item.title ?? "", image: item.image, badge: item.badgeValue,
                    accessibilityName: index < ids.count ? ids[index] : nil)
            },
            selected: nil)
        let animated = !(tabBar.items?.isEmpty ?? true)
        tabBar.setItems(barItems, animated: animated)
        select(id: storedSelectedId ?? ids.first)
        NSLog(
            "[pendi-nav][native] TabBarOverlay apply tabs=%d classic=%@ accessory=%@",
            ids.count, usesClassicBar ? "yes" : "no", accessoryId ?? "(none)")
    }

    @discardableResult
    func select(id: String?) -> Bool {
        guard let id, let index = ids.firstIndex(of: id),
            let items = tabBar.items, index < items.count
        else { return false }
        tabBar.selectedItem = items[index]
        dockedBar.select(index)
        return true
    }

    @discardableResult
    func setBadge(id: String, value: String?) -> Bool {
        guard let index = ids.firstIndex(of: id),
            let items = tabBar.items, index < items.count
        else { return false }
        items[index].badgeValue = value
        dockedBar.setBadge(index, value)
        return true
    }

    /// Height of the region the bar occludes at the bottom of the screen,
    /// in CSS points — what the web content should pad itself by.
    var bottomInset: CGFloat {
        view.layoutIfNeeded()
        guard !(tabBar.items?.isEmpty ?? true), !barView.isHidden else { return 0 }
        return max(0, view.bounds.height - barView.frame.minY)
    }

    // MARK: UITabBarDelegate

    func tabBar(_ tabBar: UITabBar, didSelect item: UITabBarItem) {
        guard item.tag >= 0, item.tag < ids.count else { return }
        onSelect?(ids[item.tag])
    }
}
