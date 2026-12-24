# Components

This page lists every MobileFX control with its closest counterpart in UIKit, SwiftUI, Compose Material 3, and Flutter. Use it to find the control for a native component you know, or to see what a control turns into on the other platform.

How to read the tables:

- Each control covers one concept on both platforms. Where a platform has a matching component, the control takes that platform's form. Where it has none, the control takes the nearest form that still feels native, and the Notes column says which platform that form comes from.
- **Stock** marks a plain JavaFX control from `javafx.scene.control`, restyled by the theme. All other names are classes in `us.hebi.mobilefx.controls`.
- A `-` means that the toolkit has no such component, and `~` marks the closest match where there is no exact equivalent.
- The Flutter column lists the Material widget first and the Cupertino widget after the slash.

The pictures show the sampler's page for each group, with iOS on the left and Android on the right. The sampler exported all of them on an iPhone 14 Pro, so the Android pictures have an iPhone's screen size and status bar. Each control's own picture is in the [controls reference](../mobilefx-controls/README.md).

Usage notes and code for each control are on its family's page in the [controls reference](../mobilefx-controls/README.md#controls), and the tokens and CSS properties are in the [CSS reference](../mobilefx-controls/docs/css-reference.md).

## Contents

- [Buttons](#buttons)
- [Selection](#selection)
- [Text fields](#text-fields)
- [Pickers and menus](#pickers-and-menus)
- [Date and time](#date-and-time)
- [Sliders and progress](#sliders-and-progress)
- [Lists](#lists)
- [Content](#content)
- [Navigation](#navigation)
- [Dialogs, sheets and messages](#dialogs-sheets-and-messages)
- [Building blocks](#building-blocks)
- [Recipes](#recipes)
- [Which skin a stock control gets](#which-skin-a-stock-control-gets)
- [Not covered yet](#not-covered-yet)

## Buttons

<img src="graphics/screens/buttons-ios-light.png" width="240" alt="Buttons page, iOS theme"> <img src="graphics/screens/buttons-android-light.png" width="240" alt="Buttons page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Button` (stock) | `UIButton` | `Button` | `Button`, `FilledTonalButton`, `ElevatedButton`, `OutlinedButton`, `TextButton` | `FilledButton`, `ElevatedButton`, `OutlinedButton`, `TextButton` / `CupertinoButton` | variants are style classes of `Styles`: accent, tonal, elevated, flat, destructive, small, large |
| `ToggleButton` (stock) | `UIButton` with a selected state | `Toggle` with the button style | `ToggleButton`, `FilledTonalToggleButton`, `OutlinedToggleButton` | `ToggleButtons` / - | |
| `IconButton` | `UIButton` with an image | `Button` with an `Image` | `IconButton`, `FilledIconButton`, `IconToggleButton` | `IconButton` / `CupertinoButton` | standard, filled, tonal and outlined, also as a toggle |
| `FloatingActionButton` | - | - | `FloatingActionButton`, `SmallFloatingActionButton`, `LargeFloatingActionButton`, `ExtendedFloatingActionButton` | `FloatingActionButton` / - | Material's, in its sizes and with a label. On iOS it becomes the last button of the top bar |
| `MenuButton`, `SplitMenuButton` (stock) | `UIButton` with a `UIMenu` | `Menu` | `DropdownMenu` on a button, `SplitButtonLayout` | `MenuAnchor`, `PopupMenuButton` / `CupertinoMenuAnchor` | the menu opens inside the scene, see [Pickers and menus](#pickers-and-menus) |
| `Hyperlink` (stock) | plain `UIButton` | `Link` | ~ `TextButton` | ~ `TextButton` / - | |

## Selection

<img src="graphics/screens/selection-ios-light.png" width="240" alt="Selection page, iOS theme"> <img src="graphics/screens/selection-android-light.png" width="240" alt="Selection page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Switch` | `UISwitch` | `Toggle` | `Switch` | `Switch` / `CupertinoSwitch` | |
| `CheckBox` (stock) | - | - | `Checkbox`, `TriStateCheckbox` | `Checkbox` / `CupertinoCheckbox` | UIKit has no check box. On iOS it is the circle of a list with several selected rows |
| `RadioButton` (stock) | a table row with a checkmark | `Picker` with the inline style | `RadioButton` | `Radio` / `CupertinoRadio` | on iOS a row with a checkmark at its end |
| `SegmentedControl` | `UISegmentedControl` | `Picker` with the segmented style | `SegmentedButton`, `SingleChoiceSegmentedButtonRow` | `SegmentedButton` / `CupertinoSlidingSegmentedControl` | |
| `TabPane` (stock) | - | - | `PrimaryTabRow`, `SecondaryTabRow`, `Tab` | `TabBar` / - | tabs inside a page. The app's main tabs are the `Shell`'s |
| `AssistChip` | - | - | `AssistChip`, `SuggestionChip`, `ElevatedAssistChip` | `ActionChip` / - | Material's. A capsule button on iOS. Without an icon it is the suggestion chip, and the style class `elevated` lifts it |
| `FilterChip` | - | - | `FilterChip`, `ElevatedFilterChip` | `FilterChip` / - | Material's. A capsule token on iOS |
| `InputChip` | - | - | `InputChip` | `InputChip` / - | Material's. On iOS a token like a mail recipient |
| `MenuChip` | pop-up `UIButton` | `Menu` | `FilterChip` with a trailing arrow and a `DropdownMenu` | - | |
| `ChipGroup` | - | - | a row of `FilterChip`s with one selected | `ChoiceChip` / - | Material's choice chips |

## Text fields

<img src="graphics/screens/text-fields-ios-light.png" width="240" alt="Text fields page, iOS theme"> <img src="graphics/screens/text-fields-android-light.png" width="240" alt="Text fields page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `TextField` (stock) | `UITextField` | `TextField` | `OutlinedTextField`, `TextField` | `TextField` / `CupertinoTextField` | Android draws the outlined field, and the filled one with the style class `filled` |
| `PasswordField` (stock) | `UITextField` with secure entry | `SecureField` | `OutlinedSecureTextField` | `TextField` with `obscureText` / `CupertinoTextField` | |
| `TextArea` (stock) | `UITextView` | `TextEditor` | `OutlinedTextField` with several lines | `TextField` with `maxLines` / `CupertinoTextField` | |
| `FormField` | `UITextField` in a form row with a footer | `LabeledContent` in a `Form` | `OutlinedTextField` with a label and supporting text | `TextFormField` / `CupertinoTextFormFieldRow` | label, icons, counter and a problem text below the field |
| `SearchBar` | `UISearchController` with its `UISearchBar` | `searchable` | `SearchBar`, `ExpandedFullScreenSearchBar` | `SearchBar`, `SearchAnchor` / `CupertinoSearchTextField` | the field and the full-screen search view it opens |
| `OneTimeCodeField` | ~ `UITextField` with the one-time-code content type | - | - | - | an extra: a box per digit, as in Apple's two-factor sign-in |
| `InputTraits` | `UITextInputTraits` | `keyboardType`, `textContentType` | `KeyboardOptions` | `TextInputType`, `TextInputAction` | which keyboard a field gets, its return key, autofill |
| `InputMasks` | - | - | ~ `VisualTransformation` | ~ `TextInputFormatter` | an extra: formats for phone numbers, cards, dates and the like |

The caret, the selection handles, the magnifier, and the edit menu come with the text skins on both platforms, just like the system provides them for a native field.

## Pickers and menus

<img src="graphics/screens/pickers-ios-light.png" width="240" alt="Pickers page, iOS theme"> <img src="graphics/screens/pickers-android-light.png" width="240" alt="Pickers page, Android theme">

<img src="images/components/menus-ios.png" width="240" alt="Menus, iOS theme"> <img src="images/components/menus-android.png" width="240" alt="Menus, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `ComboBox` (stock) | pop-up `UIButton` | `Picker` with the menu style | `ExposedDropdownMenuBox` | `DropdownMenu` / - | |
| `ChoiceBox` (stock) | pop-up `UIButton` | `Picker` with the menu style | `ExposedDropdownMenuBox` | `DropdownButton` / - | |
| `ContextMenu` (stock), `Menus` | `UIMenu`, `UIContextMenuInteraction` | `Menu`, `contextMenu` | `DropdownMenu`, `DropdownMenuItem` | `MenuAnchor` / `CupertinoContextMenu` | shown inside the scene, also with a preview of the pressed node |
| `Spinner` (stock) | `UIStepper` | `Stepper` | - | - | minus and plus around the value, also on Android |
| `WheelPicker` | `UIPickerView` | `Picker` with the wheel style | - | `ListWheelScrollView` / `CupertinoPicker` | iOS's, also on Android |
| `ColorGridPicker` | the grid of `UIColorPickerViewController` | `ColorPicker` | - | - | iOS's, also on Android |

## Date and time

<img src="graphics/screens/date-and-time-ios-light.png" width="240" alt="Date and time page, iOS theme"> <img src="graphics/screens/date-and-time-android-light.png" width="240" alt="Date and time page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `DatePicker` (stock) | compact `UIDatePicker` | `DatePicker` with the compact style | a field that opens a `DatePickerDialog` | `showDatePicker` / `CupertinoDatePicker` | |
| `CalendarView` | `UICalendarView`, inline `UIDatePicker` | `DatePicker` with the graphical style | `DatePicker` | `CalendarDatePicker` / - | |
| `DatePickerDialog` | - | - | `DatePickerDialog` | `showDatePicker` / - | Material's. The `DatePicker` opens it on Android |
| `TimePicker` | `UIDatePicker` in time mode | `DatePicker` with hour and minute | `TimePicker`, `TimeInput` | `showTimePicker` / `CupertinoDatePicker` in time mode | wheels on iOS, a field that opens the dial on Android |
| `TimePickerDialog` | - | - | `TimePickerDialog` | `showTimePicker` / - | Material's |
| `WheelDatePicker` | `UIDatePicker` with wheels | `DatePicker` with the wheel style | - | - / `CupertinoDatePicker` | iOS's, also on Android |

## Sliders and progress

<img src="graphics/screens/sliders-and-joysticks-ios-light.png" width="240" alt="Sliders and joysticks page, iOS theme"> <img src="graphics/screens/sliders-and-joysticks-android-light.png" width="240" alt="Sliders and joysticks page, Android theme">

<img src="graphics/screens/progress-and-empty-states-ios-light.png" width="240" alt="Progress and empty states page, iOS theme"> <img src="graphics/screens/progress-and-empty-states-android-light.png" width="240" alt="Progress and empty states page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Slider` (stock) | `UISlider` | `Slider` | `Slider`, `VerticalSlider` (public from material3 1.5) | `Slider` / `CupertinoSlider` | vertical with `Orientation.VERTICAL` in both skins |
| `RangeSlider` | - | - | `RangeSlider` | `RangeSlider` / - | Material's. On iOS two `UISlider` thumbs on one track |
| `Joystick` | the thumbstick of `GCVirtualController` | - | - | - | an extra, for robots and games |
| `ProgressBar` (stock) | `UIProgressView` | `ProgressView` with a value | `LinearProgressIndicator` | `LinearProgressIndicator` / `CupertinoLinearActivityIndicator` | |
| `ProgressIndicator` (stock) | `UIActivityIndicatorView` | `ProgressView` | `CircularProgressIndicator` | `CircularProgressIndicator` / `CupertinoActivityIndicator` | |
| `PullToRefresh` | `UIRefreshControl` | `refreshable` | `PullToRefreshBox` | `RefreshIndicator` / `CupertinoSliverRefreshControl` | |
| `Skeleton` | - | `redacted(reason: .placeholder)` | - | - | SwiftUI's. Placeholders in place of text and pictures that still load |
| `EmptyState` | `UIContentUnavailableConfiguration` | `ContentUnavailableView` | - | - | iOS's, also on Android |

## Lists

<img src="graphics/screens/lists-ios-light.png" width="240" alt="Lists page, iOS theme"> <img src="graphics/screens/lists-android-light.png" width="240" alt="Lists page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `ListView` (stock) | `UITableView` | `List` | `LazyColumn` | `ListView` / - | finger scrolling with the platform's fling and its bounce or stretch |
| `ScrollPane` (stock) | `UIScrollView` | `ScrollView` | `verticalScroll` | `SingleChildScrollView` / `CupertinoScrollbar` | |
| `ListItem`, `ListItemCell` | `UITableViewCell` | a row of a `List`, `LabeledContent` | `ListItem` | `ListTile` / `CupertinoListTile` | title, subtitle, leading and trailing parts, value, disclosure, a control |
| `ListGroup` | an inset-grouped section of `UITableView` | `Section` | `SegmentedListItem` | - / `CupertinoListSection` | rows on one rounded surface, with a header and a footer. A `ListView` of `ListItem`s with the style class `grouped` looks the same for a long list |
| `ListSection` | the section header of `UITableView` | the header of a `Section` | `stickyHeader` | - | stays at the top while its rows scroll |
| `SwipeRow` | swipe actions (`UIContextualAction`) | `swipeActions` | `SwipeToDismissBox` | `Dismissible` / - | |
| `ListReorder` | the reorder control of `UITableView` | `onMove` | - | `ReorderableListView` / - | |
| `SectionIndex` | `sectionIndexTitles` | - | - | - | iOS's A to Z strip, also on Android |

## Content

<img src="graphics/screens/carousels-ios-light.png" width="240" alt="Carousels page, iOS theme"> <img src="graphics/screens/carousels-android-light.png" width="240" alt="Carousels page, Android theme">

<img src="graphics/screens/cards-and-sections-ios-light.png" width="240" alt="Cards and sections page, iOS theme"> <img src="graphics/screens/cards-and-sections-android-light.png" width="240" alt="Cards and sections page, Android theme">

<img src="graphics/screens/avatars-and-tags-ios-light.png" width="240" alt="Avatars and tags page, iOS theme"> <img src="graphics/screens/avatars-and-tags-android-light.png" width="240" alt="Avatars and tags page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Card` | the surface of a grouped inset section | `GroupBox` | `Card`, `ElevatedCard`, `OutlinedCard` | `Card` / - | Material's |
| `CardGrid` | ~ `UICollectionViewCompositionalLayout` with fractional widths | `LazyVGrid` with adaptive columns | `LazyVerticalGrid(GridCells.Adaptive)` | `GridView` / - | as many columns as fit, square tiles for photos. It lays out every card, for a few dozen |
| `TitledPane` (stock) | - | `DisclosureGroup` | an expandable list item | `ExpansionTile` / `CupertinoExpansionTile` | |
| `Accordion` (stock) | - | several `DisclosureGroup`s | - | `ExpansionPanelList` / - | |
| `Carousel` | - | ~ a scroll view with `scrollTargetBehavior` | `HorizontalMultiBrowseCarousel`, `HorizontalUncontainedCarousel` | `CarouselView` / - | Material's, on both platforms |
| `Pager` | `UIPageViewController` with the scroll style | `TabView` with the page style | `HorizontalPager` | `PageView` / - | |
| `PageIndicator` | `UIPageControl` | the dots of the page style | - | - | iOS's. Compose apps draw their own dots |
| `ImageRegion` | `UIImageView` | `Image` | `Image` | `Image` | fit and fill with rounded corners that stay cheap to draw |
| `PhotoViewer` | ~ `QLPreviewController` | - | - | - | an extra, after the Photos apps: zoom, pan, pages, swipe down to close, top and bottom bars, a caption, and grows out of the app's thumbnail |
| `Avatar`, `AvatarGroup` | the Contacts monogram | - | - | `CircleAvatar` / - | an extra: a picture or initials in a circle |
| `Tag` | - | - | ~ `Badge` | ~ `Chip` / - | an extra: a small tinted status label |
| `LicensesPage` | the Acknowledgements page of iOS apps | - | Android's open source licenses screen | `LicensePage` / - | after Flutter's |
| `Tooltip` (stock) | - | `help` | `PlainTooltip` in a `TooltipBox` | `Tooltip` / - | Material's plain tooltip on a long press. An iPhone has none, so iOS uses it too |
| `NativeView` | - | `UIViewRepresentable` | `AndroidView`, and `UIKitView` in Compose Multiplatform | `AndroidView` / `UiKitView` | a view of the platform below the scene, showing through a hole at the node's place, such as `MapView`, `WebView`, `CameraView` and `MediaView` of `mobilefx-host` |

## Navigation

<img src="graphics/screens/components-ios-light.png" width="240" alt="A large title, a search bar and the tab bar, iOS theme"> <img src="graphics/screens/components-android-dark.png" width="240" alt="A search bar and the navigation bar, Android theme">

<img src="graphics/screens/top-app-bars-ios-light.png" width="240" alt="Top app bars page, iOS theme"> <img src="graphics/screens/top-app-bars-android-light.png" width="240" alt="Top app bars page, Android theme">

<img src="graphics/screens/adaptive-navigation-demo-ios-light.png" width="240" alt="Drawer demo, iOS theme"> <img src="graphics/screens/adaptive-navigation-demo-android-light.png" width="240" alt="Drawer demo, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `MobileApplication` | `UIApplicationDelegate` | `App` | the `Activity` that calls `setContent` | `runApp` | in `us.hebi.mobilefx.host`. `start(MobileRoot)` fills the root once. The host connects the theme to the phone's settings, keyboard, back, and app state |
| `MobileRoot` | the window's root view controller | the root of a `WindowGroup` | the content of `setContent` | `MaterialApp` / `CupertinoApp` | the root of the scene, with the layers for sheets, dialogs, and menus |
| `Shell` | `UITabBarController` with a `UINavigationController` per tab | `TabView` with a `NavigationStack` per tab | `NavigationBar` over a `NavHost` | `NavigationBar` with a `Navigator` / `CupertinoTabScaffold` | tabs, a stack of pages per tab, the transitions and the back gesture. A rail on wide screens |
| `Page` | `UIViewController` | a view with `navigationTitle` and `toolbar` | `Scaffold` | `Scaffold` / `CupertinoPageScaffold` | one screen: top bar, content, bottom bar, floating action button. Built once and shown many times |
| `TopAppBar` | `UINavigationBar` | `toolbar`, `navigationTitle` | `TopAppBar`, `CenterAlignedTopAppBar`, `MediumTopAppBar`, `LargeTopAppBar` | `AppBar`, `SliverAppBar` / `CupertinoNavigationBar`, `CupertinoSliverNavigationBar` | collapsing large title, subtitle, actions with overflow, selection mode |
| `BottomAppBar` | `UIToolbar` | `ToolbarItemGroup` at the bottom bar | `BottomAppBar` | `BottomAppBar` / - | |
| `NavigationDrawer` | ~ the sidebar of `UISplitViewController` | ~ `NavigationSplitView` | `ModalNavigationDrawer`, `NavigationDrawerItem` | `NavigationDrawer` / - | Material's, also on iOS |
| `ListDetailPage` | `UISplitViewController` | `NavigationSplitView` | `ListDetailPaneScaffold` | - | a list beside its detail on a wide screen, one after the other on a phone |

## Dialogs, sheets and messages

<img src="graphics/screens/dialogs-and-snackbars-ios-light.png" width="240" alt="Dialogs and snackbars page, iOS theme"> <img src="graphics/screens/dialogs-and-snackbars-android-light.png" width="240" alt="Dialogs and snackbars page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `SceneDialog` | `UIAlertController` as an alert | `alert` | `AlertDialog`, `BasicAlertDialog` | `AlertDialog` / `CupertinoAlertDialog` | takes a JavaFX `DialogPane`, also with fields |
| `ActionSheet` | `UIAlertController` as an action sheet | `confirmationDialog` | `ModalBottomSheet` with a list of actions | `showModalBottomSheet` / `CupertinoActionSheet` | on iOS a popover from its button, on Android a bottom sheet |
| `BottomSheet` | `UISheetPresentationController` | `sheet` with `presentationDetents` and `presentationSizing` | `ModalBottomSheet` | `showModalBottomSheet` / `CupertinoSheetRoute` | detents, a drag handle, scrolling content, on an iPad a form or page sheet |
| `SideSheet` | - | - | - | - | Material 3's modal side sheet. Compose has no composable for it. Also on iOS |
| `Popover` | `UIPopoverPresentationController` | `popover` | ~ a menu's surface | - | iOS's. At a phone's width it shows as a bottom sheet, as UIKit adapts its own |
| `Snackbar` | - | - | `Snackbar`, `SnackbarHost` | `SnackBar` / - | Material's. On iOS a banner that slides down from the top |

All of these show inside the app's scene, on the layers of _MobileRoot_, and follow the `show`, `hide`, and `isShowing` methods of JavaFX's `PopupWindow`. [Architecture](architecture.md#one-scene-many-layers) explains why.

## Building blocks

These are the parts the controls are built from. They are public so that an app can build its own controls from them:

| MobileFX | Closest native idea | What it is |
|---|---|---|
| `MobileTheme` | `UIAppearance` and trait collections, `MaterialTheme` | the platform's look for the whole app: light and dark, accent, animations, text size |
| `TextRole` | Dynamic Type text styles, the Material 3 type scale | the text styles, which follow the system's text size |
| `ThemeTokens` | system colors, `MaterialTheme.colorScheme` | the color roles an app may read and override |
| `Icon`, `Icons` | SF Symbols, Material Symbols | the built-in line icons |
| `Styles` | - | the style classes of the variants, as constants |
| `Motion`, `Spring`, `Fling`, `SpringTransition` | `UISpringTimingParameters`, Compose's `spring` and the Material motion tokens | durations, curves and springs of both platforms |
| `Gestures`, `Drag` | gesture recognizers, `pointerInput` | tap, double tap, long press, swipe, pinch and a finger to follow |
| `FingerScroller` | `UIScrollView`, `Scrollable` | finger scrolling with fling, bounce or stretch for a `ScrollPane` or a list |
| `Action`, `ActionStyle` | `UIAlertAction`, `UIContextualAction` | an action of a sheet, a swipe row or a bar |

## Recipes

SwiftUI's `ShareLink` and Compose's share intent are buttons that open the system's share sheet. In MobileFX, this is an `IconButton` or a `Button` whose action calls `MobileFiles.shareText(text, subject)`, or `shareFiles(files, subject)` for files, as described in [Services](services.md#mobilefiles):

```java
var share = new IconButton(Icons.SHARE, () -> MobileFiles.shareText("https://example.com/item/42", "Item 42"));
```

`Icons.IOS_SHARE` is the SF Symbols square with an arrow, and `Icons.SHARE` is Material's three dots.

## Which skin a stock control gets

The two stylesheets pick the skin of every control with `-fx-skin`. A stock control not listed below keeps JavaFX's own skin and is restyled by CSS alone. This is the case for `CheckBox`, `Hyperlink`, `Label`, `Separator`, `ContextMenu`, and `Tooltip`.

The themes pick a skin by the style class of a stock control. An app should not put a stock style class such as `menu-button` on another control. JavaFX then logs "Failed to load skin" and keeps the default skin. Use a different style class instead.

| Control | iOS | Android |
|---|---|---|
| `Button` | JavaFX's `ButtonSkin`, dims while pressed | `RippleButtonSkin` |
| `ToggleButton` | JavaFX's `ToggleButtonSkin` | `RippleToggleButtonSkin` |
| `RadioButton` | `CheckmarkRadioButtonSkin` | JavaFX's `RadioButtonSkin` |
| `Slider` | `CupertinoSliderSkin` | `MaterialSliderSkin` |
| `ProgressBar` | `CupertinoProgressBarSkin` | `MaterialProgressBarSkin` |
| `ProgressIndicator` | `CupertinoProgressIndicatorSkin` | `MaterialProgressIndicatorSkin` |
| `TextField`, `PasswordField` | `CaretTextFieldSkin` | `MaterialTextFieldSkin` |
| `TextArea` | `CaretTextAreaSkin` | `CaretTextAreaSkin`, `MaterialTextAreaSkin` in a `FormField` |
| `Spinner` | `StepperSkin` | `StepperSkin` |
| `ComboBox` | `ScrollingComboBoxSkin`, rows with a checkmark | `ScrollingComboBoxSkin` |
| `ChoiceBox` | `DropDownChoiceBoxSkin` | `DropDownChoiceBoxSkin` |
| `MenuButton`, `SplitMenuButton` | `TouchMenuButtonSkin` | `TouchMenuButtonSkin` |
| `DatePicker` | `CalendarDatePickerSkin` | `CalendarDatePickerSkin` |
| `TimePicker` | `WheelTimePickerSkin` | `DialTimePickerSkin` |
| `TabPane` | `IndicatorTabPaneSkin` | `IndicatorTabPaneSkin` |
| `TitledPane`, `Accordion` | `DisclosureTitledPaneSkin`, `DisclosureAccordionSkin` | the same |
| `ListView` | `ScrollingListViewSkin` | `ScrollingListViewSkin` |
| `ScrollPane` | `ScrollingScrollPaneSkin` | `ScrollingScrollPaneSkin` |
| `DialogPane` | `CupertinoButtonBarSkin` for its buttons | `MaterialButtonBarSkin` |

`TableView` and `TreeView` are styled but keep JavaFX's skins, so they scroll with the stock pan and have no fling. `Pagination` is styled for iOS only, since `Pager` and `PageIndicator` are the mobile forms. `ToolBar`, `SplitPane`, `ColorPicker`, `TreeTableView`, and `MenuBar` are not styled, because `TopAppBar` and `BottomAppBar`, `ListDetailPage`, and `ColorGridPicker` take their places. A view that uses these controls anyway can add `theme/third-party/modena-compat.css`, which maps Modena's colors to the theme's. The controls then show in the theme's colors with Modena's shapes.

## Not covered yet

The controls cover what a phone app is commonly made of in both toolkits, but not every component of either. These are the known gaps an app is most likely to miss first:

- Chrome for tablets and foldables, such as the wide navigation rail, the permanent and dismissible drawers, and a non-modal side sheet. The regular rail does exist, and the _Shell_ shows it from the medium width on.
- A step indicator for wizards, which Material calls a stepper. _Spinner_ is a different control, the minus and plus buttons of UIStepper.
- A date range picker, a combined date and time picker, and a countdown timer.
- A data table. `TableView` is styled but keeps JavaFX's skin, and `TreeTableView` is not styled.
- Material 3 Expressive, with its wavy progress, the loading indicator, button groups, and split button layouts.
- SwiftUI's `PasteButton`, which pastes without the system's prompt to allow the paste.
- UIKit's menu palettes, the title menu and the back history menu of a navigation bar, and search tokens.
- A grid that recycles its cells, as `UICollectionView` and `LazyVerticalGrid` do.
- The translucent materials of iOS. We follow the shapes and sizes of the current iOS, but not the glass.
- Android's predictive back animation. The back gesture itself works.

[Limitations](limitations.md) lists what lies outside the controls, such as an image cache, form validation, and right-to-left layouts.
