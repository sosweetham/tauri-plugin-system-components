//
//  ProgressComponent.swift
//  tauri-plugin-system-components
//

import UIKit

/// UIProgressView — display only.
enum ProgressComponent: ComponentBuilder {
    static func make(_ args: CreateComponentArgs, _ ctx: ComponentContext) -> UIView? {
        let props = args.props
        let control = UIProgressView(progressViewStyle: .default)
        control.progress = Float(props?.value ?? 0)
        if let tint = props?.tint.flatMap(ColorUtil.from(hex:)) {
            control.progressTintColor = tint
        }
        if props?.width == nil {
            // UIProgressView has no intrinsic width: without one it collapses to a
            // sliver (and so does its glass capsule). Same default as the slider.
            // Below required: a frame or explicit width (absolute placement, a
            // later width update) wins over this default instead of conflicting.
            let fallback = control.widthAnchor.constraint(equalToConstant: 160)
            fallback.priority = .defaultHigh
            fallback.isActive = true
        }
        return control
    }

    static func update(_ control: UIView, _ props: ComponentPropsArgs) {
        if let progress = control as? UIProgressView, let value = props.value {
            progress.setProgress(Float(value), animated: true)
        }
    }
}
