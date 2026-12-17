import XCTest
import UIKit
@testable import tauri_plugin_system_components

final class SegmentedAndDocumentTests: XCTestCase {
    private func decode<T: Decodable>(_ type: T.Type, _ json: String) throws -> T {
        try JSONDecoder().decode(type, from: Data(json.utf8))
    }

    private func segmented(in view: UIView) -> ComponentSegmentedControl? {
        if let control = view as? ComponentSegmentedControl { return control }
        return view.subviews.lazy.compactMap { self.segmented(in: $0) }.first
    }

    @MainActor func testSegmentedSelectionSurvivesItemRebuild() throws {
        var events: [(String, String, String?)] = []
        let ctx = ComponentContext(
            emit: { id, event, _, _, detail in events.append((id, event, detail)) },
            webView: nil, makeChild: { _ in nil })
        let args = try decode(CreateComponentArgs.self, """
        {"id":"days","kind":"segmented","props":{"items":[{"id":"mon","title":"Mon"},{"id":"tue","title":"Tue"},{"id":"wed","title":"Wed","badge":"3"}],"selectedId":"tue"}}
        """)
        let view = try XCTUnwrap(SegmentedComponent.make(args, ctx))
        let control = try XCTUnwrap(segmented(in: view))
        XCTAssertEqual(control.numberOfSegments, 3)
        XCTAssertEqual(control.selectedSegmentIndex, 1)
        // A badged segment is drawn as an image that VoiceOver can still read.
        XCTAssertEqual(control.imageForSegment(at: 2)?.accessibilityLabel, "Wed, 3")

        // New items with the selected id at a different index: selection follows the id.
        SegmentedComponent.update(view, try decode(ComponentPropsArgs.self, """
        {"items":[{"id":"sun","title":"Sun"},{"id":"mon","title":"Mon"},{"id":"tue","title":"Tue"}]}
        """))
        XCTAssertEqual(control.numberOfSegments, 3)
        XCTAssertEqual(control.selectedSegmentIndex, 2)

        // Selection set by update is silent; a user tap reports the id.
        SegmentedComponent.update(view, try decode(ComponentPropsArgs.self, #"{"selectedId":"sun"}"#))
        XCTAssertEqual(control.selectedSegmentIndex, 0)
        XCTAssertTrue(events.isEmpty)
        control.selectedSegmentIndex = 1
        control.sendActions(for: .valueChanged)
        XCTAssertEqual(events.last?.0, "days")
        XCTAssertEqual(events.last?.1, "select")
        XCTAssertEqual(events.last?.2, "mon")

        // Items without the selected id: the first is selected and reported.
        events.removeAll()
        SegmentedComponent.update(view, try decode(ComponentPropsArgs.self, """
        {"items":[{"id":"fri","title":"Fri"},{"id":"sat","title":"Sat"}]}
        """))
        XCTAssertEqual(control.selectedSegmentIndex, 0)
        XCTAssertEqual(events.count, 1)
        XCTAssertEqual(events.first?.0, "days")
        XCTAssertEqual(events.first?.1, "select")
        XCTAssertEqual(events.first?.2, "fri")
    }

    @MainActor func testDocumentPinSticksAndStopsAtContainingBlock() throws {
        let scrollView = UIScrollView(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        scrollView.contentSize = CGSize(width: 390, height: 4000)
        scrollView.contentInsetAdjustmentBehavior = .never
        let view = UIView()
        scrollView.addSubview(view)
        let props = try decode(ComponentPropsArgs.self, """
        {"x":16,"y":300,"width":358,"height":40,"stickyTop":8,"stickyBottom":1000}
        """)
        let pin = ScrollPin(view: view, scrollView: scrollView, props: props)
        pin.observe()
        defer { pin.invalidate() }

        pin.apply()
        XCTAssertEqual(view.frame, CGRect(x: 16, y: 300, width: 358, height: 40))

        // Not reached yet: scrolls with the page.
        scrollView.contentOffset.y = 200
        XCTAssertEqual(view.frame.minY, 300)

        // Past it: stuck 8pt below the visible top.
        scrollView.contentOffset.y = 500
        XCTAssertEqual(view.frame.minY, 508)

        // The containing block ends at 1000: the view stops with its bottom there.
        scrollView.contentOffset.y = 2000
        XCTAssertEqual(view.frame.minY, 960)
    }
}
