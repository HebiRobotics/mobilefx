import XCTest

// Real touches on the JavaFX button, which has no accessibility element, so the test taps a point.
// TAP_X and TAP_Y are fractions of the screen, set as TEST_RUNNER_TAP_X and TEST_RUNNER_TAP_Y for xcodebuild.
// TAP_COUNT is 1 for a button that leaves the app.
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
        for _ in 1...(Int(environment["TAP_COUNT"] ?? "") ?? 2) {
            button.tap()
            sleep(1)
        }
        attachScreenshot("tapped")
    }

    // The text field has no accessibility element either, so FIELD_X and FIELD_Y say where it is. Types on
    // the software keyboard, which the simulator shows unless a hardware keyboard is connected to it, and the
    // screenshots show what arrived: a word the keyboard corrects, deleted characters, a character at a caret
    // that a tap moved, and the return key
    func testTypeIntoField() {
        let app = XCUIApplication()
        app.launch()
        sleep(5)

        let environment = ProcessInfo.processInfo.environment
        let x = Double(environment["FIELD_X"] ?? "") ?? 0.5
        let y = Double(environment["FIELD_Y"] ?? "") ?? 0.33
        app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap()
        let keyboard = app.keyboards.firstMatch
        let shown = keyboard.waitForExistence(timeout: 5)
        attachScreenshot("focused")
        XCTAssertTrue(shown, "no software keyboard")
        guard shown else {
            return
        }

        for key in ["H", "e", "l", "l", "o", "space", "w", "r", "l", "d", "space"] {
            keyboard.keys[key].tap()
        }
        sleep(1)
        attachScreenshot("typed")
        keyboard.keys["delete"].tap()
        keyboard.keys["delete"].tap()
        sleep(1)
        attachScreenshot("deleted")

        app.coordinate(withNormalizedOffset: CGVector(dx: 0.12, dy: y)).tap()
        sleep(1)
        keyboard.keys["x"].tap()
        sleep(1)
        attachScreenshot("inserted")
        keyboard.buttons["Return"].tap()
        sleep(1)
        attachScreenshot("entered")
    }

    // The spinner below the field asks for the number pad, which has no return key
    func testTypeIntoSpinner() {
        let app = XCUIApplication()
        app.launch()
        sleep(5)

        let environment = ProcessInfo.processInfo.environment
        let x = Double(environment["SPINNER_X"] ?? "") ?? 0.2
        let y = Double(environment["SPINNER_Y"] ?? "") ?? 0.39
        app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap()
        let keyboard = app.keyboards.firstMatch
        let shown = keyboard.waitForExistence(timeout: 5)
        attachScreenshot("digits")
        XCTAssertTrue(shown, "no software keyboard")
        guard shown else {
            return
        }
        keyboard.keys["7"].tap()
        sleep(1)
        attachScreenshot("seven")
    }

    private func attachScreenshot(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

}
