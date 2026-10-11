import XCTest

// Real touches on the JavaFX button, which has no accessibility element, so the test taps a point.
// TAP_X and TAP_Y are fractions of the screen, set as TEST_RUNNER_TAP_X and TEST_RUNNER_TAP_Y for xcodebuild.
final class TapTests: XCTestCase {

    func testTapButtonTwice() {
        let app = XCUIApplication()
        app.launch()
        sleep(5)
        attachScreenshot("launched")

        let environment = ProcessInfo.processInfo.environment
        let x = Double(environment["TAP_X"] ?? "") ?? 0.15
        let y = Double(environment["TAP_Y"] ?? "") ?? 0.2
        let button = app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
        for _ in 1...2 {
            button.tap()
            sleep(1)
        }
        attachScreenshot("tapped")
    }

    private func attachScreenshot(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

}
