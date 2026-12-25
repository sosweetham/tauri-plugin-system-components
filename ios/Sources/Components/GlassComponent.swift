//
//  GlassComponent.swift
//  tauri-plugin-system-components
//

import UIKit

/// A bare glass panel — real UIGlassEffect on iOS 26, material blur before
/// that. Pair with `below` + `absolute` placement to back DOM cards.
enum GlassComponent: ComponentBuilder {
    static func make(_ args: CreateComponentArgs, _ ctx: ComponentContext) -> UIView? {
        let props = args.props
        let effect = makeGlassEffect(
            style: props?.glassStyle, tint: props?.tint.flatMap(ColorUtil.from(hex:)))
        let control = UIVisualEffectView(effect: effect)
        control.clipsToBounds = true
        control.layer.cornerRadius = CGFloat(props?.cornerRadius ?? 18)
        return control
    }
}
