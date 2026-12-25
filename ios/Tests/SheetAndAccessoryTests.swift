import XCTest
import UIKit
@testable import tauri_plugin_system_components

final class SheetAndAccessoryTests: XCTestCase {
    private func row(
        _ id: String, _ kind: SheetRowKind, badge: String? = nil, value: String? = nil,
        options: [SheetOption] = []
    ) -> SheetRow {
        SheetRow(
            id: id, kind: kind, label: id, detail: nil, image: nil, sfSymbol: nil, badge: badge,
            destructive: false, value: value, on: false, placeholder: nil, options: options)
    }

    private func views<T: UIView>(_ type: T.Type, in view: UIView) -> [T] {
        (view as? T).map { [$0] } ?? view.subviews.flatMap { views(type, in: $0) }
    }

    @MainActor private func show(_ controller: UIViewController) -> UIWindow {
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        window.rootViewController = controller
        window.isHidden = false
        window.layoutIfNeeded()
        return window
    }

    @MainActor private func cell(_ sheet: SheetController, _ index: Int) throws -> UITableViewCell {
        let table = try XCTUnwrap(views(UITableView.self, in: sheet.view).first)
        table.layoutIfNeeded()
        return try XCTUnwrap(table.cellForRow(at: IndexPath(row: index, section: 0)))
    }

    @MainActor func testSelectRowShowsItsButton() throws {
        let sheet = SheetController()
        sheet.rows = [
            row(
                "units", .select, value: "km",
                options: [
                    SheetOption(value: "km", label: "Kilometres"),
                    SheetOption(value: "mi", label: String(repeating: "Miles ", count: 30)),
                ])
        ]
        let window = show(sheet)
        defer { window.isHidden = true }
        let cell = try cell(sheet, 0)
        let button = try XCTUnwrap(cell.accessoryView as? UIButton)
        XCTAssertEqual(button.title(for: .normal), "Kilometres")
        XCTAssertGreaterThan(button.frame.width, 44)
        XCTAssertGreaterThan(button.frame.height, 20)
        XCTAssertTrue(cell.bounds.contains(button.convert(button.bounds, to: cell)))
        let actions = try XCTUnwrap(button.menu?.children as? [UIAction])
        XCTAssertEqual(actions.map(\.state), [.on, .off])
    }

    @MainActor func testPickingAnOptionUpdatesTheRowAndReportsIt() throws {
        guard #available(iOS 16.0, *) else { throw XCTSkip("performWithSender needs iOS 16") }
        let sheet = SheetController()
        sheet.rows = [
            row(
                "units", .select, value: "km",
                options: [
                    SheetOption(value: "km", label: "km"),
                    SheetOption(value: "mi", label: "Miles, not kilometres"),
                ]),
            row("save", .submit),
        ]
        var fields: [[String]] = []
        var submitted: [String: String] = [:]
        sheet.onField = { fields.append([$0, $1]) }
        sheet.onSubmit = { submitted = $1 }
        let window = show(sheet)
        defer { window.isHidden = true }
        let button = try XCTUnwrap(try cell(sheet, 0).accessoryView as? UIButton)
        let before = button.frame.width
        try XCTUnwrap(button.menu?.children.last as? UIAction).performWithSender(nil, target: nil)
        XCTAssertEqual(fields, [["units", "mi"]])
        XCTAssertEqual(button.title(for: .normal), "Miles, not kilometres")
        XCTAssertGreaterThan(button.frame.width, before)
        XCTAssertEqual((button.menu?.children as? [UIAction])?.map(\.state), [.off, .on])
        let save = try XCTUnwrap(views(UIButton.self, in: try cell(sheet, 1).contentView).first)
        save.sendActions(for: .touchUpInside)
        XCTAssertEqual(submitted["units"], "mi")
    }

    @MainActor func testSelectRowLeavesRoomForTheCaption() throws {
        let sheet = SheetController()
        sheet.rows = [
            row(
                "units", .select, value: "long",
                options: [SheetOption(value: "long", label: String(repeating: "Miles ", count: 30))])
        ]
        let window = show(sheet)
        defer { window.isHidden = true }
        let button = try XCTUnwrap(try cell(sheet, 0).accessoryView as? UIButton)
        XCTAssertLessThanOrEqual(button.frame.width, 195)

        // Rotated: the same button follows the new width, both ways.
        for size in [CGSize(width: 844, height: 390), CGSize(width: 280, height: 844)] {
            window.frame.size = size
            sheet.view.frame.size = size
            sheet.view.layoutIfNeeded()
            XCTAssertEqual(button.frame.width, size.width / 2, accuracy: 1)
        }
    }

    @MainActor func testBadgeTextIsCentred() throws {
        let sheet = SheetController()
        sheet.rows = [row("inbox", .action, badge: "4")]
        let window = show(sheet)
        defer { window.isHidden = true }
        let pill = try XCTUnwrap(try cell(sheet, 0).accessoryView)
        let badge = try XCTUnwrap(views(UILabel.self, in: pill).first)
        XCTAssertEqual(badge.textAlignment, .center)
        XCTAssertGreaterThanOrEqual(badge.frame.width, 20)
    }

    @MainActor func testDatesParseWithAndWithoutFractionalSeconds() throws {
        let expected = Date(timeIntervalSince1970: 1_798_356_600)
        for string in [
            "2026-12-27T07:30:00Z", "2026-12-27T07:30:00.000Z", "2026-12-27T07:30:00.123456Z",
            "2026-12-27T13:00:00+05:30", "2026-12-27T13:00:00.000+05:30",
        ] {
            XCTAssertEqual(SheetController.parseDate(string), expected, string)
        }
        XCTAssertNil(SheetController.parseDate("tomorrow"))

        let sheet = SheetController()
        sheet.rows = [row("when", .datetime, value: "2026-12-27T07:30:00.000Z")]
        let window = show(sheet)
        defer { window.isHidden = true }
        let picker = try XCTUnwrap(try cell(sheet, 0).accessoryView as? UIDatePicker)
        XCTAssertEqual(picker.date, expected)
    }

    private let tabs = """
        [{"id":"home","title":"Home","sfSymbol":"house"},{"id":"saved","title":"Saved","sfSymbol":"bookmark"}]
        """

    private func avatar() -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: 50, height: 50)).image {
            UIColor.red.setFill()
            $0.fill(CGRect(x: 0, y: 0, width: 50, height: 50))
        }
    }

    @MainActor func testHidingTheBarHidesTheFloatingAccessory() throws {
        guard #available(iOS 26.0, *) else { throw XCTSkip("the button floats from iOS 26") }
        let overlay = TabBarOverlayController()
        let window = show(overlay)
        defer { window.isHidden = true }
        overlay.apply(items: try JSONDecoder().decode([TabItemArgs].self, from: Data(tabs.utf8)), selectedId: nil)
        func button() -> UIButton? {
            overlay.view.subviews.compactMap { $0 as? UIButton }.first
        }
        overlay.setAccessory(id: "me", image: avatar(), sfSymbol: nil, title: "Profile")
        XCTAssertEqual(button()?.accessibilityLabel, "Profile")
        XCTAssertEqual(button()?.isHidden, false)
        overlay.setBarHidden(true)
        XCTAssertEqual(button()?.isHidden, true)
        // Reconfigured while hidden: the new button must not appear on its own.
        overlay.setAccessory(id: "me", image: avatar(), sfSymbol: nil)
        XCTAssertEqual(button()?.accessibilityLabel, "Account")
        XCTAssertEqual(button()?.isHidden, true)
        overlay.setBarHidden(false)
        XCTAssertEqual(button()?.isHidden, false)
    }

    @MainActor func testDockedAccessoryUsesItsTitleAndImage() throws {
        let overlay = TabBarOverlayController()
        let window = show(overlay)
        defer { window.isHidden = true }
        overlay.setDocked(true)
        overlay.apply(items: try JSONDecoder().decode([TabItemArgs].self, from: Data(tabs.utf8)), selectedId: nil)
        overlay.setAccessory(id: "me", image: avatar(), sfSymbol: "person", title: "Me")
        let item = try XCTUnwrap(overlay.tabBar.items?.last)
        XCTAssertEqual(item.title, "Me")
        // A bitmap keeps its colours; a symbol would be a tinted template.
        XCTAssertEqual(item.image?.renderingMode, .alwaysOriginal)
        XCTAssertEqual(item.image?.isSymbolImage, false)
        XCTAssertEqual(overlay.dockedBar.itemCount, 3)

        overlay.setAccessory(id: "me", image: nil, sfSymbol: "person")
        XCTAssertEqual(overlay.tabBar.items?.last?.title, "Account")
        XCTAssertEqual(overlay.tabBar.items?.last?.image?.isSymbolImage, true)
    }
}
