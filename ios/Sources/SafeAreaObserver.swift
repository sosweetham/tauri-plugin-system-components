//
//  SafeAreaObserver.swift
//  tauri-plugin-system-components
//
//  An invisible view filling the webview that reports safe-area changes
//  (rotation, status bar, home indicator) for `onSafeAreaChanged`.
//

import UIKit

final class SafeAreaObserverView: UIView {
    var onChange: ((UIEdgeInsets) -> Void)?
    private var last: UIEdgeInsets?

    override init(frame: CGRect) {
        super.init(frame: frame)
        autoresizingMask = [.flexibleWidth, .flexibleHeight]
        isUserInteractionEnabled = false
        backgroundColor = .clear
        isAccessibilityElement = false
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    override func safeAreaInsetsDidChange() {
        super.safeAreaInsetsDidChange()
        report()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        report()
    }

    private func report() {
        // The window's insets: the webview covers it edge to edge, and that is
        // what `env(safe-area-inset-*)` reports with `viewport-fit=cover`.
        let insets = window?.safeAreaInsets ?? safeAreaInsets
        guard window != nil, insets != last else { return }
        last = insets
        onChange?(insets)
    }
}
