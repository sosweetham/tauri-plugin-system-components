//
//  DockedTabBar.swift
//  tauri-plugin-system-components
//
//  The `style: "docked"` tab bar: a solid, full-width bar on the bottom edge
//  that extends under the home indicator. On iOS 26 a standalone UITabBar
//  always floats as a Liquid Glass capsule, so the docked bar is built from
//  plain UIKit controls and looks the same on every iOS version.
//

import UIKit

final class DockedTabBar: UIView {
    /// Height of the item row, excluding the home-indicator inset.
    static let rowHeight: CGFloat = 50

    /// Called with the index of a tapped item.
    var onSelect: ((Int) -> Void)?

    /// Accent for the selected item; nil uses the view's tint colour.
    var accent: UIColor? {
        didSet { buttons.forEach { $0.accent = accent } }
    }

    private let stack = UIStackView()
    private let separator = UIView()
    private var buttons: [DockedTabButton] = []

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .systemBackground
        separator.backgroundColor = .separator
        separator.translatesAutoresizingMaskIntoConstraints = false
        stack.axis = .horizontal
        stack.distribution = .fillEqually
        stack.translatesAutoresizingMaskIntoConstraints = false
        addSubview(stack)
        addSubview(separator)
        let guide = safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            separator.topAnchor.constraint(equalTo: topAnchor),
            separator.leadingAnchor.constraint(equalTo: leadingAnchor),
            separator.trailingAnchor.constraint(equalTo: trailingAnchor),
            separator.heightAnchor.constraint(equalToConstant: 1 / max(1, UIScreen.main.scale)),
            stack.topAnchor.constraint(equalTo: topAnchor),
            stack.leadingAnchor.constraint(equalTo: guide.leadingAnchor),
            stack.trailingAnchor.constraint(equalTo: guide.trailingAnchor),
            stack.heightAnchor.constraint(equalToConstant: Self.rowHeight),
            // The bar's own bottom is pinned to the screen edge by its parent;
            // the row sits above the home indicator.
            stack.bottomAnchor.constraint(equalTo: guide.bottomAnchor),
        ])
        accessibilityTraits = .tabBar
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    struct Item {
        let title: String
        let image: UIImage?
        let badge: String?
    }

    func setItems(_ items: [Item], selected: Int?) {
        buttons.forEach { $0.removeFromSuperview() }
        buttons = items.enumerated().map { index, item in
            let button = DockedTabButton(title: item.title, image: item.image)
            button.badge = item.badge
            button.accent = accent
            button.addAction(
                UIAction { [weak self] _ in self?.onSelect?(index) }, for: .touchUpInside)
            stack.addArrangedSubview(button)
            return button
        }
        select(selected)
    }

    func select(_ index: Int?) {
        for (i, button) in buttons.enumerated() { button.isSelected = i == index }
    }

    func setBadge(_ index: Int, _ value: String?) {
        guard index >= 0, index < buttons.count else { return }
        buttons[index].badge = value
    }

    var itemCount: Int { buttons.count }
}

/// One item of the docked bar: icon over a label, with an optional badge.
final class DockedTabButton: UIControl {
    private let icon = UIImageView()
    private let label = UILabel()
    private let badgeLabel = BadgeLabel()
    private let title: String

    var accent: UIColor? { didSet { refreshColors() } }

    var badge: String? {
        didSet {
            badgeLabel.text = badge
            badgeLabel.isHidden = badge == nil
            accessibilityValue = badge
        }
    }

    override var isSelected: Bool {
        didSet {
            refreshColors()
            accessibilityTraits = isSelected ? [.button, .selected] : .button
        }
    }

    init(title: String, image: UIImage?) {
        self.title = title
        super.init(frame: .zero)
        icon.image = image
        icon.contentMode = .scaleAspectFit
        icon.preferredSymbolConfiguration = UIImage.SymbolConfiguration(pointSize: 20, weight: .medium)
        icon.translatesAutoresizingMaskIntoConstraints = false
        icon.isUserInteractionEnabled = false
        label.text = title
        label.font = .systemFont(ofSize: 10, weight: .medium)
        label.adjustsFontForContentSizeCategory = false
        label.textAlignment = .center
        label.lineBreakMode = .byTruncatingTail
        label.translatesAutoresizingMaskIntoConstraints = false
        badgeLabel.isHidden = true
        badgeLabel.translatesAutoresizingMaskIntoConstraints = false
        addSubview(icon)
        addSubview(label)
        addSubview(badgeLabel)
        let hasTitle = !title.isEmpty
        label.isHidden = !hasTitle
        NSLayoutConstraint.activate([
            icon.centerXAnchor.constraint(equalTo: centerXAnchor),
            icon.widthAnchor.constraint(equalToConstant: 26),
            icon.heightAnchor.constraint(equalToConstant: 26),
            hasTitle
                ? icon.topAnchor.constraint(equalTo: topAnchor, constant: 5)
                : icon.centerYAnchor.constraint(equalTo: centerYAnchor),
            label.topAnchor.constraint(equalTo: icon.bottomAnchor, constant: 2),
            label.leadingAnchor.constraint(greaterThanOrEqualTo: leadingAnchor, constant: 2),
            label.trailingAnchor.constraint(lessThanOrEqualTo: trailingAnchor, constant: -2),
            label.centerXAnchor.constraint(equalTo: centerXAnchor),
            badgeLabel.centerXAnchor.constraint(equalTo: icon.trailingAnchor, constant: 2),
            badgeLabel.centerYAnchor.constraint(equalTo: icon.topAnchor, constant: 2),
        ])
        isAccessibilityElement = true
        accessibilityLabel = title.isEmpty ? nil : title
        accessibilityTraits = .button
        refreshColors()
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    private func refreshColors() {
        let color = isSelected ? (accent ?? tintColor ?? .systemBlue) : .secondaryLabel
        icon.tintColor = color
        label.textColor = color
    }

    override func tintColorDidChange() {
        super.tintColorDidChange()
        refreshColors()
    }

    override var isHighlighted: Bool {
        didSet { alpha = isHighlighted ? 0.55 : 1 }
    }
}

/// Red capsule badge; an empty string draws a dot, like UITabBarItem.
private final class BadgeLabel: UILabel {
    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .systemRed
        textColor = .white
        font = .systemFont(ofSize: 11, weight: .semibold)
        textAlignment = .center
        clipsToBounds = true
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    override var intrinsicContentSize: CGSize {
        if (text ?? "").isEmpty { return CGSize(width: 8, height: 8) }
        let size = super.intrinsicContentSize
        return CGSize(width: max(18, size.width + 10), height: 18)
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        layer.cornerRadius = bounds.height / 2
    }
}
