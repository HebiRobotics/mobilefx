# Components

Most MobileFX controls have a counterpart in UIKit, SwiftUI, Compose Material 3, or Flutter. The tables below help to find the control for a native component that you know, and to see what a control looks like on the other platform.

How to read the tables:

- Each control covers one concept on both platforms. If a platform has a matching component, the control looks like that component. Otherwise, it uses the nearest form that still feels native, and the Notes column says which platform that form comes from.
- **Stock** marks a plain JavaFX control from `javafx.scene.control` that is restyled by the theme. All other controls are classes in `us.hebi.mobilefx.controls`.
- A `-` means that the toolkit has no such component, and `~` marks the closest match if there is no exact equivalent.
- The Flutter column lists the Material widget first and the Cupertino widget after the slash.

The pictures show the page of the sampler for each group, with iOS on the left and Android on the right. All of them were exported on an iPhone 14 Pro, so the Android pictures also have the screen size and the status bar of an iPhone.

The [controls reference](../mobilefx-controls/README.md#controls) has a picture, usage notes, and code for each control. The tokens and CSS properties are in the [CSS reference](../mobilefx-controls/docs/css-reference.md).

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
- [Dialogs, sheets, and messages](#dialogs-sheets-and-messages)
- [Building blocks](#building-blocks)
- [Recipes](#recipes)
- [Which skin a stock control gets](#which-skin-a-stock-control-gets)
- [Not covered yet](#not-covered-yet)

## Buttons

<img src="graphics/screens/buttons-ios-light.png" width="240" alt="Buttons page, iOS theme"> <img src="graphics/screens/buttons-android-light.png" width="240" alt="Buttons page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Button` (stock) | `UIButton` | `Button` | `Button`, `FilledTonalButton`, `ElevatedButton`, `OutlinedButton`, `TextButton` | `FilledButton`, `ElevatedButton`, `OutlinedButton`, `TextButton` / `CupertinoButton` | the variants are style classes in `Styles`: accent, tonal, elevated, flat, destructive, small, and large |
| `ToggleButton` (stock) | `UIButton` with a selected state | `Toggle` with the button style | `ToggleButton`, `FilledTonalToggleButton`, `OutlinedToggleButton` | `ToggleButtons` / - | |
| `IconButton` | `UIButton` with an image | `Button` with an `Image` | `IconButton`, `FilledIconButton`, `IconToggleButton` | `IconButton` / `CupertinoButton` | standard, filled, tonal, and outlined, also as a toggle |
| `FloatingActionButton` | - | - | `FloatingActionButton`, `SmallFloatingActionButton`, `LargeFloatingActionButton`, `ExtendedFloatingActionButton` | `FloatingActionButton` / - | from Material, with the same sizes and an optional label. On iOS it becomes the last button of the top bar |
| `MenuButton`, `SplitMenuButton` (stock) | `UIButton` with a `UIMenu` | `Menu` | `DropdownMenu` on a button, `SplitButtonLayout` | `MenuAnchor`, `PopupMenuButton` / `CupertinoMenuAnchor` | the menu opens inside the scene, see [Pickers and menus](#pickers-and-menus) |
| `Hyperlink` (stock) | plain `UIButton` | `Link` | ~ `TextButton` | ~ `TextButton` / - | |

## Selection

<img src="graphics/screens/selection-ios-light.png" width="240" alt="Selection page, iOS theme"> <img src="graphics/screens/selection-android-light.png" width="240" alt="Selection page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Switch` | `UISwitch` | `Toggle` | `Switch` | `Switch` / `CupertinoSwitch` | |
| `CheckBox` (stock) | - | - | `Checkbox`, `TriStateCheckbox` | `Checkbox` / `CupertinoCheckbox` | UIKit has no check box. On iOS it looks like the circle in a list with multiple selection |
| `RadioButton` (stock) | a table row with a checkmark | `Picker` with the inline style | `RadioButton` | `Radio` / `CupertinoRadio` | on iOS a row with a checkmark at the end |
| `SegmentedControl` | `UISegmentedControl` | `Picker` with the segmented style | `SegmentedButton`, `SingleChoiceSegmentedButtonRow` | `SegmentedButton` / `CupertinoSlidingSegmentedControl` | |
| `TabPane` (stock) | - | - | `PrimaryTabRow`, `SecondaryTabRow`, `Tab` | `TabBar` / - | tabs inside a page. The main tabs of an app belong in the `Shell` |
| `AssistChip` | - | - | `AssistChip`, `SuggestionChip`, `ElevatedAssistChip` | `ActionChip` / - | from Material. On iOS a capsule button. Without an icon it is the suggestion chip, and the style class `elevated` adds a shadow |
| `FilterChip` | - | - | `FilterChip`, `ElevatedFilterChip` | `FilterChip` / - | from Material. On iOS a capsule |
| `InputChip` | - | - | `InputChip` | `InputChip` / - | from Material. On iOS it looks like a mail recipient |
| `MenuChip` | pop-up `UIButton` | `Menu` | `FilterChip` with a trailing arrow and a `DropdownMenu` | - | |
| `ChipGroup` | - | - | a row of `FilterChip`s with one selected | `ChoiceChip` / - | the choice chips of Material |

## Text fields

<img src="graphics/screens/text-fields-ios-light.png" width="240" alt="Text fields page, iOS theme"> <img src="graphics/screens/text-fields-android-light.png" width="240" alt="Text fields page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `TextField` (stock) | `UITextField` | `TextField` | `OutlinedTextField`, `TextField` | `TextField` / `CupertinoTextField` | on Android an outlined field, or a filled one with the style class `filled` |
| `PasswordField` (stock) | `UITextField` with secure entry | `SecureField` | `OutlinedSecureTextField` | `TextField` with `obscureText` / `CupertinoTextField` | |
| `TextArea` (stock) | `UITextView` | `TextEditor` | `OutlinedTextField` with several lines | `TextField` with `maxLines` / `CupertinoTextField` | |
| `FormField` | `UITextField` in a form row with a footer | `LabeledContent` in a `Form` | `OutlinedTextField` with a label and supporting text | `TextFormField` / `CupertinoTextFormFieldRow` | a label, icons, a counter, and an error text below the field |
| `SearchBar` | `UISearchController` with its `UISearchBar` | `searchable` | `SearchBar`, `ExpandedFullScreenSearchBar` | `SearchBar`, `SearchAnchor` / `CupertinoSearchTextField` | a field that opens a full-screen search view |
| `OneTimeCodeField` | ~ `UITextField` with the one-time-code content type | - | - | - | an extra: a box per digit, as in Apple's two-factor sign-in |
| `InputTraits` | `UITextInputTraits` | `keyboardType`, `textContentType` | `KeyboardOptions` | `TextInputType`, `TextInputAction` | the type of keyboard for a field, the return key, and autofill |
| `InputMasks` | - | - | ~ `VisualTransformation` | ~ `TextInputFormatter` | an extra: formats for phone numbers, card numbers, IBANs, and custom patterns |

On both platforms, text fields have the caret, the selection handles, the magnifier, and the edit menu of a native field.

## Pickers and menus

<img src="graphics/screens/pickers-ios-light.png" width="240" alt="Pickers page, iOS theme"> <img src="graphics/screens/pickers-android-light.png" width="240" alt="Pickers page, Android theme">

<img src="images/components/menus-ios.png" width="240" alt="Menus, iOS theme"> <img src="images/components/menus-android.png" width="240" alt="Menus, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `ComboBox` (stock) | pop-up `UIButton` | `Picker` with the menu style | `ExposedDropdownMenuBox` | `DropdownMenu` / - | |
| `ChoiceBox` (stock) | pop-up `UIButton` | `Picker` with the menu style | `ExposedDropdownMenuBox` | `DropdownButton` / - | |
| `ContextMenu` (stock), `Menus` | `UIMenu`, `UIContextMenuInteraction` | `Menu`, `contextMenu` | `DropdownMenu`, `DropdownMenuItem` | `MenuAnchor` / `CupertinoContextMenu` | shown inside the scene, also with a preview of the pressed node |
| `Spinner` (stock) | `UIStepper` | `Stepper` | - | - | minus and plus around the value, also on Android |
| `WheelPicker` | `UIPickerView` | `Picker` with the wheel style | - | `ListWheelScrollView` / `CupertinoPicker` | from iOS, also on Android |
| `ColorGridPicker` | the grid of `UIColorPickerViewController` | `ColorPicker` | - | - | from iOS, also on Android |

## Date and time

<img src="graphics/screens/date-and-time-ios-light.png" width="240" alt="Date and time page, iOS theme"> <img src="graphics/screens/date-and-time-android-light.png" width="240" alt="Date and time page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `DatePicker` (stock) | compact `UIDatePicker` | `DatePicker` with the compact style | a field that opens a `DatePickerDialog` | `showDatePicker` / `CupertinoDatePicker` | |
| `CalendarView` | `UICalendarView`, inline `UIDatePicker` | `DatePicker` with the graphical style | `DatePicker` | `CalendarDatePicker` / - | |
| `DatePickerDialog` | - | - | `DatePickerDialog` | `showDatePicker` / - | from Material. The `DatePicker` opens it on Android |
| `TimePicker` | `UIDatePicker` in time mode | `DatePicker` with hour and minute | `TimePicker`, `TimeInput` | `showTimePicker` / `CupertinoDatePicker` in time mode | wheels on iOS, a field that opens the dial on Android |
| `TimePickerDialog` | - | - | `TimePickerDialog` | `showTimePicker` / - | from Material |
| `WheelDatePicker` | `UIDatePicker` with wheels | `DatePicker` with the wheel style | - | - / `CupertinoDatePicker` | from iOS, also on Android |

## Sliders and progress

<img src="graphics/screens/sliders-and-joysticks-ios-light.png" width="240" alt="Sliders and joysticks page, iOS theme"> <img src="graphics/screens/sliders-and-joysticks-android-light.png" width="240" alt="Sliders and joysticks page, Android theme">

<img src="graphics/screens/progress-and-empty-states-ios-light.png" width="240" alt="Progress and empty states page, iOS theme"> <img src="graphics/screens/progress-and-empty-states-android-light.png" width="240" alt="Progress and empty states page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Slider` (stock) | `UISlider` | `Slider` | `Slider`, `VerticalSlider` (public from material3 1.5) | `Slider` / `CupertinoSlider` | vertical with `Orientation.VERTICAL` in both skins |
| `RangeSlider` | - | - | `RangeSlider` | `RangeSlider` / - | from Material. On iOS two `UISlider` thumbs on one track |
| `Joystick` | the thumbstick of `GCVirtualController` | - | - | - | an extra, for robots and games |
| `ProgressBar` (stock) | `UIProgressView` | `ProgressView` with a value | `LinearProgressIndicator` | `LinearProgressIndicator` / `CupertinoLinearActivityIndicator` | |
| `ProgressIndicator` (stock) | `UIActivityIndicatorView` | `ProgressView` | `CircularProgressIndicator` | `CircularProgressIndicator` / `CupertinoActivityIndicator` | |
| `PullToRefresh` | `UIRefreshControl` | `refreshable` | `PullToRefreshBox` | `RefreshIndicator` / `CupertinoSliverRefreshControl` | |
| `Skeleton` | - | `redacted(reason: .placeholder)` | - | - | from SwiftUI. Placeholders for text and pictures that are still loading |
| `EmptyState` | `UIContentUnavailableConfiguration` | `ContentUnavailableView` | - | - | from iOS, also on Android |

## Lists

<img src="graphics/screens/lists-ios-light.png" width="240" alt="Lists page, iOS theme"> <img src="graphics/screens/lists-android-light.png" width="240" alt="Lists page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `ListView` (stock) | `UITableView` | `List` | `LazyColumn` | `ListView` / - | finger scrolling with the fling of the platform, and with the bounce of iOS or the stretch of Android |
| `ScrollPane` (stock) | `UIScrollView` | `ScrollView` | `verticalScroll` | `SingleChildScrollView` / `CupertinoScrollbar` | |
| `ListItem`, `ListItemCell` | `UITableViewCell` | a row of a `List`, `LabeledContent` | `ListItem` | `ListTile` / `CupertinoListTile` | title, subtitle, leading and trailing parts, value, disclosure, and a control |
| `ListGroup` | an inset-grouped section of `UITableView` | `Section` | `SegmentedListItem` | - / `CupertinoListSection` | rows on a rounded surface, with a header and a footer. For long lists, a `ListView` of `ListItem`s with the style class `grouped` looks the same |
| `ListSection` | the section header of `UITableView` | the header of a `Section` | `stickyHeader` | - | the header stays at the top while the rows scroll |
| `SwipeRow` | swipe actions (`UIContextualAction`) | `swipeActions` | `SwipeToDismissBox` | `Dismissible` / - | |
| `ListReorder` | the reorder control of `UITableView` | `onMove` | - | `ReorderableListView` / - | |
| `SectionIndex` | `sectionIndexTitles` | - | - | - | the A to Z strip of iOS, also on Android |

## Content

<img src="graphics/screens/carousels-ios-light.png" width="240" alt="Carousels page, iOS theme"> <img src="graphics/screens/carousels-android-light.png" width="240" alt="Carousels page, Android theme">

<img src="graphics/screens/cards-and-sections-ios-light.png" width="240" alt="Cards and sections page, iOS theme"> <img src="graphics/screens/cards-and-sections-android-light.png" width="240" alt="Cards and sections page, Android theme">

<img src="graphics/screens/avatars-and-tags-ios-light.png" width="240" alt="Avatars and tags page, iOS theme"> <img src="graphics/screens/avatars-and-tags-android-light.png" width="240" alt="Avatars and tags page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `Card` | the surface of a grouped inset section | `GroupBox` | `Card`, `ElevatedCard`, `OutlinedCard` | `Card` / - | from Material |
| `CardGrid` | ~ `UICollectionViewCompositionalLayout` with fractional widths | `LazyVGrid` with adaptive columns | `LazyVerticalGrid(GridCells.Adaptive)` | `GridView` / - | as many columns as fit, or square tiles for photos. It is meant for a few dozen cards, because it lays out all of them |
| `TitledPane` (stock) | - | `DisclosureGroup` | an expandable list item | `ExpansionTile` / `CupertinoExpansionTile` | |
| `Accordion` (stock) | - | several `DisclosureGroup`s | - | `ExpansionPanelList` / - | |
| `Carousel` | - | ~ a scroll view with `scrollTargetBehavior` | `HorizontalMultiBrowseCarousel`, `HorizontalUncontainedCarousel` | `CarouselView` / - | from Material, on both platforms |
| `Pager` | `UIPageViewController` with the scroll style | `TabView` with the page style | `HorizontalPager` | `PageView` / - | |
| `PageIndicator` | `UIPageControl` | the dots of the page style | - | - | from iOS. Compose has no component for the dots |
| `ImageRegion` | `UIImageView` | `Image` | `Image` | `Image` | fit and fill, with rounded corners that are cheap to draw |
| `PhotoViewer` | ~ `QLPreviewController` | - | - | - | an extra that works like the Photos apps: zoom, pan, pages, swipe down to close, top and bottom bars, and a caption. It grows out of the thumbnail in the app |
| `Avatar`, `AvatarGroup` | the Contacts monogram | - | - | `CircleAvatar` / - | an extra: a picture or initials in a circle |
| `Tag` | - | - | ~ `Badge` | ~ `Chip` / - | an extra: a small tinted status label |
| `LicensesPage` | the Acknowledgements page of iOS apps | - | the open source licenses screen of Android | `LicensePage` / - | modeled after Flutter |
| `Tooltip` (stock) | - | `help` | `PlainTooltip` in a `TooltipBox` | `Tooltip` / - | the plain tooltip of Material on a long press. iPhones have no tooltips, so iOS uses it too |
| `NativeView` | - | `UIViewRepresentable` | `AndroidView`, and `UIKitView` in Compose Multiplatform | `AndroidView` / `UiKitView` | a view of the platform that is visible through a hole in the scene. Examples are `MapView`, `WebView`, `CameraView`, and `MediaView` in `mobilefx-host` |

## Navigation

<img src="graphics/screens/components-ios-light.png" width="240" alt="A large title, a search bar, and the tab bar, iOS theme"> <img src="graphics/screens/components-android-dark.png" width="240" alt="A search bar and the navigation bar, Android theme">

<img src="graphics/screens/top-app-bars-ios-light.png" width="240" alt="Top app bars page, iOS theme"> <img src="graphics/screens/top-app-bars-android-light.png" width="240" alt="Top app bars page, Android theme">

<img src="graphics/screens/adaptive-navigation-demo-ios-light.png" width="240" alt="Drawer demo, iOS theme"> <img src="graphics/screens/adaptive-navigation-demo-android-light.png" width="240" alt="Drawer demo, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `MobileApplication` | `UIApplicationDelegate` | `App` | the `Activity` that calls `setContent` | `runApp` | in `us.hebi.mobilefx.host`. `start(MobileRoot)` fills the root once. The host connects the theme to the settings, the keyboard, the back action, and the app state of the phone |
| `MobileRoot` | the root view controller of the window | the root of a `WindowGroup` | the content of `setContent` | `MaterialApp` / `CupertinoApp` | the root of the scene, with the layers for sheets, dialogs, and menus |
| `Shell` | `UITabBarController` with a `UINavigationController` per tab | `TabView` with a `NavigationStack` per tab | `NavigationBar` over a `NavHost` | `NavigationBar` with a `Navigator` / `CupertinoTabScaffold` | tabs, a stack of pages per tab, the transitions, and the back gesture. On wide screens a rail on Android and a sidebar on the iPad |
| `Page` | `UIViewController` | a view with `navigationTitle` and `toolbar` | `Scaffold` | `Scaffold` / `CupertinoPageScaffold` | one screen with a top bar, content, a bottom bar, and a floating action button. It is built once and shown many times |
| `TopAppBar` | `UINavigationBar` | `toolbar`, `navigationTitle` | `TopAppBar`, `CenterAlignedTopAppBar`, `MediumTopAppBar`, `LargeTopAppBar` | `AppBar`, `SliverAppBar` / `CupertinoNavigationBar`, `CupertinoSliverNavigationBar` | a collapsing large title, a subtitle, actions with an overflow menu, and a selection mode |
| `BottomAppBar` | `UIToolbar` | `ToolbarItemGroup` at the bottom bar | `BottomAppBar` | `BottomAppBar` / - | |
| `NavigationDrawer` | ~ the sidebar of `UISplitViewController` | ~ `NavigationSplitView` | `ModalNavigationDrawer`, `NavigationDrawerItem` | `NavigationDrawer` / - | from Material, also on iOS |
| `ListDetailPage` | `UISplitViewController` | `NavigationSplitView` | `ListDetailPaneScaffold` | - | a list and the detail side by side on a wide screen. On a phone the detail opens on top of the list |

## Dialogs, sheets, and messages

<img src="graphics/screens/dialogs-and-snackbars-ios-light.png" width="240" alt="Dialogs and snackbars page, iOS theme"> <img src="graphics/screens/dialogs-and-snackbars-android-light.png" width="240" alt="Dialogs and snackbars page, Android theme">

| MobileFX | UIKit | SwiftUI | Compose Material 3 | Flutter | Notes |
|---|---|---|---|---|---|
| `SceneDialog` | `UIAlertController` as an alert | `alert` | `AlertDialog`, `BasicAlertDialog` | `AlertDialog` / `CupertinoAlertDialog` | takes a JavaFX `DialogPane`, also with fields |
| `ActionSheet` | `UIAlertController` as an action sheet | `confirmationDialog` | `ModalBottomSheet` with a list of actions | `showModalBottomSheet` / `CupertinoActionSheet` | on iOS a popover next to the button, on Android a bottom sheet |
| `BottomSheet` | `UISheetPresentationController` | `sheet` with `presentationDetents` and `presentationSizing` | `ModalBottomSheet` | `showModalBottomSheet` / `CupertinoSheetRoute` | detents, a drag handle, and scrolling content. On an iPad a form sheet or a page sheet |
| `SideSheet` | - | - | - | - | the modal side sheet of Material 3, also on iOS. Compose has no composable for it |
| `Popover` | `UIPopoverPresentationController` | `popover` | ~ the surface of a menu | - | from iOS. On a phone it is shown as a bottom sheet, as in UIKit |
| `Snackbar` | - | - | `Snackbar`, `SnackbarHost` | `SnackBar` / - | from Material. On iOS a banner that slides down from the top |

All of these are shown inside the scene of the app, on the layers of _MobileRoot_. They have the methods `show`, `hide`, and `isShowing`, similar to `PopupWindow` in JavaFX. [Architecture](architecture.md#one-scene-many-layers) explains why.

## Building blocks

The controls are built from the parts below. They are public, so an app can use them for custom controls:

| MobileFX | Closest native idea | What it is |
|---|---|---|
| `MobileTheme` | `UIAppearance` and trait collections, `MaterialTheme` | the look of the whole app: light and dark, accent, animations, and text size |
| `TextRole` | Dynamic Type text styles, the Material 3 type scale | the text styles, which follow the text size of the system |
| `ThemeTokens` | system colors, `MaterialTheme.colorScheme` | the color roles that an app may read and override |
| `Icon`, `Icons` | SF Symbols, Material Symbols | the built-in line icons |
| `Styles` | - | constants for the style classes of the variants |
| `Motion`, `Spring`, `Fling`, `SpringTransition` | `UISpringTimingParameters`, `spring` in Compose, and the Material motion tokens | durations, curves, and springs of both platforms |
| `Gestures`, `Drag` | gesture recognizers, `pointerInput` | tap, double tap, long press, swipe, pinch, and drag |
| `FingerScroller` | `UIScrollView`, `Scrollable` | finger scrolling with a fling, and a bounce or stretch, for a `ScrollPane` or a list |
| `Action`, `ActionStyle` | `UIAlertAction`, `UIContextualAction` | an action of a sheet, a swipe row, or a bar |

## Recipes

`ShareLink` in SwiftUI and the share intent of Android are typically a button that opens the share sheet of the system. In MobileFX this is an `IconButton` or a `Button` that calls `MobileFiles.shareText(text, subject)`, or `shareFiles(files, subject)` for files. [Services](services.md#mobilefiles) has the details:

```java
var share = new IconButton(Icons.SHARE, () -> MobileFiles.shareText("https://example.com/item/42", "Item 42"));
```

`Icons.IOS_SHARE` is the square with an arrow from SF Symbols, and `Icons.SHARE` is the icon with three dots from Material.

## Which skin a stock control gets

The two stylesheets select the skin of a control with `-fx-skin`. Stock controls that are not in the table keep the default skin of JavaFX and are only restyled by CSS. Examples are `CheckBox`, `Hyperlink`, `Label`, `Separator`, `ContextMenu`, and `Tooltip`.

The themes select the skins by the style class of the stock control. An app should therefore not add a stock style class such as `menu-button` to another control. JavaFX would log "Failed to load skin" and keep the default skin.

| Control | iOS | Android |
|---|---|---|
| `Button` | `ButtonSkin` of JavaFX, dims while pressed | `RippleButtonSkin` |
| `ToggleButton` | `ToggleButtonSkin` of JavaFX | `RippleToggleButtonSkin` |
| `RadioButton` | `CheckmarkRadioButtonSkin` | `RadioButtonSkin` of JavaFX |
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
| `DialogPane` | `CupertinoButtonBarSkin` for the buttons | `MaterialButtonBarSkin` for the buttons |

Some stock controls are not fully supported:

- `TableView` and `TreeView` are styled but keep the default skins, so they scroll without a fling.
- `Pagination` is only styled for iOS. `Pager` and `PageIndicator` are the mobile alternatives.
- `ToolBar`, `SplitPane`, `ColorPicker`, `TreeTableView`, and `MenuBar` are not styled. `TopAppBar` and `BottomAppBar`, `ListDetailPage`, and `ColorGridPicker` replace most of them.

An app that needs these controls anyway can add `theme/third-party/modena-compat.css`, which maps the colors of Modena to the colors of the theme. The controls then have the colors of the theme and the shapes of Modena.

## Not covered yet

The controls cover the common parts of a phone app, but not every component of both toolkits. These are the known gaps that are most likely to matter for an app:

- Parts of the layout for tablets and foldables, such as a dismissible drawer and a non-modal side sheet. The navigation rail does exist, and the _Shell_ shows it on Android from the medium width on.
- A step indicator for wizards, which Material calls a stepper. _Spinner_ is a different control with minus and plus buttons, like UIStepper.
- A date range picker, a combined date and time picker, and a countdown timer.
- A data table for touch. `TableView` is styled but keeps the default skin, and `TreeTableView` is not styled.
- Parts of Material 3 Expressive, such as the wavy progress indicators, the loading indicator, button groups, and the split button layouts.
- `PasteButton` in SwiftUI, which pastes without a permission prompt of the system.
- Menu palettes, the title menu and the back history menu of a navigation bar, and search tokens in UIKit.
- A grid that recycles its cells, like `UICollectionView` and `LazyVerticalGrid`.
- The translucent materials of iOS. The controls follow the shapes and sizes of the current iOS, but they do not have the glass effect.
- The predictive back animation of Android. The back gesture itself works.

[Limitations](limitations.md) lists what is missing outside of the controls, such as an image cache, form validation, and right-to-left layouts.
