# Lists

Rows with their groups and sections, scrolling, and the carousels, pagers, images, and avatars that go into them.

Each picture shows iOS and Android, light and dark.

## ListItem

A list row with an optional leading node, a title over a muted subtitle, a trailing node such as a tag or a switch (several in an `HBox`), and an accessory at the end. The whole row is the touch target while it has an `onAction` handler or uses its `gestures()`. A plain row leaves the taps to its buttons. A tap runs the tap of `gestures()` and fires `onAction`. `setContent` puts a node under the text, for example a slider or a progress bar, or several in a `VBox`.

![ListItem](../images/controls/lists--disclosure-and-switch.png)

On iOS it is a UITableViewCell, with a gray highlight that fades after the release and a separator inset to the text. On Android it is Material 3's list item with the ripple and without dividers, unless the row or an ancestor has the style class `dividers`. The `DISCLOSURE` accessory is the iOS chevron for a row that opens a page, and shows nothing on Android. `CHECKMARK` is a check in the accent color, and `DETAIL` is an info button that fires `onDetail`.

```java
var row = new ListItem();
row.setTitle("Arm");
row.setSubtitle("3 modules");
row.setTrailing(new Tag(Tag.Kind.WARNING, "40 C"));
row.setAccessory(ListItem.Accessory.DISCLOSURE);
row.setOnAction(event -> shell.push(new ArmPage()));
```

`setCheckable(true)` puts a row into a selection mode. The platform's mark at the start of the row shows `checked`, and a tap on the row toggles it. On iOS the mark is the circle of a list's edit mode, filled with the accent when checked. On Android it is Compose's leading check box. A checked row gets the tint of a selected row on both platforms. The app itself shows and hides the accessories and trailing buttons of its rows for the mode. A screen reader reads the row as one check box.

```java
for (var row : rows) {
    row.setCheckable(selecting);
}
var picked = rows.stream().filter(ListItem::isChecked).toList();
```

## ListGroup

Rows under an optional header, inset from the sides with rounded outer corners, like SwiftUI's `Section`. On iOS it is UITableView's inset grouped section. On Android it is Compose's segmented list items. `setFooter` adds a muted, wrapping text under the rows. A page of groups goes into `Page.createGroupedScrollPane` for the grouped background. A long list is a `ListView` of `ListItem`s with the style class `grouped`, which looks the same.

```java
var robot = new ListGroup("Robot", ListItem.toggle("Connected", connected), new ListItem("Firmware", "1.4.2"));
robot.setFooter("Changes apply on the next start.");
page.setContent(Page.createGroupedScrollPane(new VBox(robot, about)));
```

## ListSection

The header of a section of rows, like UITableView's section header. Compose's lists have such a header too. `setSticky(true)` pins it at the top of a scrolling pane until the next header pushes it up. As an item of a `ListView` its cell is not a list item, so a tap on it selects nothing.

```java
var arms = new ListSection("Arms");
arms.setSticky(true);
rows.getChildren().addAll(arms, new ListItem("Arm 1"), new ListItem("Arm 2"));
```

## SectionIndex

A narrow strip of section titles at the trailing edge of a list, UITableView's section index on iOS. A tap or a drag along it picks the section under the finger, with a haptic for each new one. Android has no section index, so it uses the same strip in Material's type and colors. Given a `ScrollPane` and its `ListSection`s it jumps the pane to each header. Given only titles it runs `onAction`, and `getSelectedIndex()` tells which one. The app places it over the list's trailing edge.

```java
var index = new SectionIndex(scroll, arms, grippers, bases);
var indexed = new StackPane(scroll, index);
StackPane.setAlignment(index, Pos.CENTER_RIGHT);
```

![SectionIndex](../images/controls/lists--section-index.png)

## SwipeRow

A row dragged to the left by a finger to uncover actions behind it, like the mail lists of both platforms. Released past half of the actions or with a flick, it stays open. Otherwise it goes back. A tap on the open row closes it, and so does a touch anywhere else. On iOS that touch does nothing else, as in a UITableView. On Android it also taps or scrolls what is under it. A pressed button in the row is released when the row starts to swipe.

![SwipeRow](../images/controls/lists--swipe-and-reorder.png)

On iOS the row follows the finger past its actions. Released past about half of its width, it runs the first action, the one at the edge, like UIKit's full swipe. On iOS the row then moves into place with a spring that starts at the finger's speed. On Android it takes 200 ms on Material's standard curve. `ActionStyle.DESTRUCTIVE` draws an action red. A swipe action cannot be `DISABLED`. `setSwipeEnabled(false)` closes the row and ignores drags, for example while the list is in selection mode. `reset()` closes the row with its animation, `closeAtOnce()` without it, for example in a list cell that gets another item.

```java
var swipe = new SwipeRow(row)
        .addAction(Icons.REFRESH, "Again", this::repeat)
        .addAction(Icons.CLOSE, "Delete", this::delete, ActionStyle.DESTRUCTIVE);
```

![SwipeRow](../images/controls/lists--swipe-and-reorder.png)

The two platforms work differently:

- iOS: the row stays open if it is released past half of the actions or with a flick, so the user can tap on one of them. Otherwise it goes back. If the row is released past about half of its width, it runs the first action, like a full swipe in UIKit. A tap on the open row or a touch anywhere else only closes the row.
- Android: each side only shows the first action, and the row never stays open, like SwipeToDismissBox in Compose. The action runs if the row is released with a flick, past 56 px while still moving out, or past half of its width. Otherwise the row goes back within 200 ms.

The first action is therefore the most important one, since it is the only one that users can reach by swiping on Android. A button inside the row does not fire if the row starts to swipe.

- `ActionStyle.DESTRUCTIVE` draws an action in red. `ActionStyle.DISABLED` is not allowed for swipe actions.
- `setSwipeEnabled(false)` closes the row and ignores drags, for example while the list is in selection mode.
- `reset()` closes the row with an animation. `closeAtOnce()` closes it immediately, for example when a list cell gets another item.

### Changing the actions

`addAction` adds to the list `getActions()`, and `addLeadingAction` adds to the list `getLeadingActions()` for the other side. Both lists start with the action at the edge.

The lists can change at any time, for example if an action depends on the state of the row. A change closes the row, and the next swipe shows the new actions:

```java
var remove = new Action(Icons.CLOSE, "Remove", this::remove, ActionStyle.DESTRUCTIVE);
module.onlineProperty().subscribe(online -> {
    if (online) {
        swipe.getActions().remove(remove);
    } else if (!swipe.getActions().contains(remove)) {
        swipe.getActions().add(0, remove);
    }
});
```

## PullToRefresh

Pulling a list down past its top shows a refresh indicator. Releasing it past the threshold refreshes. The indicator follows the finger at half its speed.

- On iOS it is UIRefreshControl's plain spinner, whose spokes appear one by one as the pull goes on. The list moves down with it, as with a UIRefreshControl.
- On Android it is Material's disc with an arrow. The list stays where it is and the indicator comes down over it, as in a SwipeRefreshLayout.

A `Runnable` refresh sets `refreshing`, and the indicator turns until the app sets it to false, as with UIRefreshControl's endRefreshing and SwipeRefreshLayout's setRefreshing(false). A `BooleanSupplier` refresh returns false when it cannot run right now. Its indicator turns once, or until a longer refresh is done when the constructor also gets `busy`. Setting `refreshing` to false ends those refreshes as well. A lambda with a single boolean expression as its body, such as `() -> items.setAll(load())`, picks the `BooleanSupplier` form, so its indicator turns only once. For the `Runnable` form, put such a body in a block: `() -> { items.setAll(load()); }`. `PullToRefresh` is a `StackPane` that holds the scroll pane and the indicator, and it replaces the scroll pane in the layout, for example as the page's content. Give the scroll pane its content first. A `ListView` works the same way, with the theme's list skin.

```java
var scroll = new ScrollPane(rows);
var pull = new PullToRefresh(scroll, this::reload);
setContent(pull);
// once the reload is done
pull.setRefreshing(false);
```

## ScrollPane and ListView

A plain `ScrollPane` gets `ScrollingScrollPaneSkin` and a plain `ListView` gets `ScrollingListViewSkin`. A finger scrolls them once a drag passes the touch slop. After the release they keep moving as far and as long as the platform's fling. On iOS that is the fling of UIScrollView. On Android it is the fling of RecyclerView. They show a thin scroll bar only while they move. On iOS the bar is UIScrollView's indicator, a 3 pt thumb that stays 3 pt off the edge, with no track behind it. On Android the fling is AOSP's OverScroller. A vendor's own lists on the same phone may differ, for example One UI's go farther after a slow flick. A press during a fling stops it and does not count as a tap. A tap on a list cell selects it even when the finger moved a little.

Past an edge, iOS has UIScrollView's rubber band and bounce, even for content shorter than the pane. Android has the stretching edge effect of Android 12, only when the content overflows. A `ScrollPane` scrolls sideways when only its horizontal bar may show, or when its content overflows only sideways, such as a plot in a page. It then leaves vertical drags to the page around it. A list inside a list of the same direction scrolls on its own while it overflows, and a drag that starts at its end goes to the outer list. A `TextArea` keeps its stock scrolling, since its drags select text. For a pane whose drags the app handles itself, such as plots it pages through, `Scrolling.claimDrags(pane)` turns off finger scrolling. It can be called before or after the skin is created.

On iOS a `ListView` looks like a plain UITableView, without a frame and with a line under each row that starts and ends at the text margins. On Android it keeps its outline and has no dividers. Its rows are as wide as the list, as in UITableView and LazyColumn, so a long line ends in an ellipsis instead of pushing trailing content out of view. A cell that shows a `ListItem`, as its graphic or in a `SwipeRow`, uses the row's height and divider instead of the list's row height and line.

A row with an `onAction`, such as one that opens a page, is not selected by a tap, like Compose's clickable ListItem. That way a tapped row is not still selected when the user comes back, and the `ListItem` shows the press instead. A row without `onAction` still gets selected.

`Scrolling.setOnEndReached(scroll, handler)` runs the handler once the scroll comes within one viewport of the end of its content, like React Native's onEndReached, for example to load the next page of a feed. It runs once per approach, and again after the content grew or the scroll moved away and came back. It also runs for a first page shorter than the screen. A `ListView` with the theme's list skin gets the same for its items, with the distance estimated from the visible rows.

`Scrolling.setOnStartReached(scroll, handler)` does the same at the start, for example for a chat that loads older messages above. It runs once the scroll has left the start and comes back within one viewport of it, so a list or page that just starts at its top does not run it. It runs again after more content came in above. In a list, items added above the visible rows leave those rows where they are, as Compose's LazyColumn keeps its first visible item. In a list whose rows stack from the end, as in a chat, rows shorter than the list still count as being at the start. A `ScrollPane` keeps its offset instead, so content added above moves what is visible.

`Scrolling.setStackFromEnd(list, true)` stacks the rows of a list from the end, as in a chat and as Android's stackFromEnd does. Rows shorter than the list sit at its end, and new rows keep the end in view until the user scrolls away. `Scrolling.atEndProperty(list)` tells whether the last row shows, for example to hide a button that jumps to the latest message.

## Carousel

A row of items, such as image cards, scrolled sideways by a finger. It is Material 3's carousel on both platforms. `MULTI_BROWSE` shows large items from the start, then a medium and a small one, which grow and shrink as they scroll. `HERO` shows one large item and a small one. Both stop on an item. `UNCONTAINED` items all have the same width and can stop anywhere, after a flick as far as a native scroll view would go. Each item is clipped to its shape, not scaled. iOS has no carousel of its own, so it gets this one with the iOS corner radius and the paging of iOS scroll views. `indexProperty()` is the first large item, and setting it scrolls to that item.

```java
var carousel = new Carousel(cards);
carousel.setLayout(Carousel.Layout.HERO);
```

![Carousel](../images/controls/carousels--multi-browse.png)

## Pager

Pages as wide as the pager, one at a time, dragged sideways to the next by a finger, like Compose's `HorizontalPager`. On iOS it matches the scroll style of UIPageViewController. After a release the pager stops on the page before or after the finger. On iOS it stops where a paged UIScrollView would. On Android it moves one page in the direction of a flick, or otherwise to the nearer page. Either way it moves at most one page. `selectedIndexProperty()` is the page on screen. Setting it or calling `select` moves to that page on the same spring as after a release, with a cross-fade in place under `CROSS_FADE`, and at once with animations `OFF`.

![Pager](../images/controls/carousels--pager-with-page-dots.png)

Unlike JavaFX's `Pagination`, which builds a page when it shows, every page stays in the scene at full size, and the pages out of view are hidden. That way, for example, plot axes on hidden pages keep updating. `setPannable(false)` leaves sideways drags to the content, such as a plot the finger scrubs, and the pages then only change from code. A `PageIndicator` shows the dots. A screen reader reads the visible page and scrolls one page at a time.

```java
var pager = new Pager(charts);
var dots = new PageIndicator(pager);
next.setOnAction(event -> pager.setSelectedIndex(pager.getSelectedIndex() + 1));
```

## ImageRegion

An image that fills a region, like UIImageView and Compose's Image, for example as an item of a `Carousel` or a `Pager` or as a tile of a photo grid. `CROP`, the default, scales the image to fill the region and crops it around its center. `FIT` fits it inside, centered, with the background around it. The corners follow the region's background radius. It has no size of its own and takes the size from its parent or its pref size. Until the image is loaded the background shows (`-color-image-region-bg`).

```java
var picture = new ImageRegion(product.picture());
picture.setContentMode(ImageRegion.ContentMode.FIT);
picture.setPrefHeight(160);
```

## Avatar

A person's picture in a circle, or without a picture the initials of their name on a tint, modeled on Material 3's avatar and the iOS Contacts monogram. On iOS it is gray with white initials. On Android it is Material's primary container. The initials come from the first and the last word of the name. `initials` sets the app's own, a short text such as a device's model ("T25"). A screen reader reads the name. Three-letter initials get the pseudo-class `:long`, for which the theme uses a smaller font that fits the circle at each size.

![Avatar](../images/controls/avatars-and-tags--sizes-and-initials.png)

The tint is `-color-avatar-bg` with initials in `-color-avatar-fg`, which an app sets in its stylesheet or on a single avatar. The property `colorByName` (`-mobile-color-by-name` in a stylesheet) picks one of the theme's eight tones from the name instead (`-color-avatar-1` to `-color-avatar-8` and their `-fg`). The same name always gets the same tone. An app's own `-color-avatar-bg` still wins. `Avatar.Size` is `SMALL`, `MEDIUM` or `LARGE`, and the theme sets the sizes.

An `AvatarGroup` overlaps its avatars, each with a ring in the background color, and shows a "+N" avatar for the people beyond `maxShown`.

```java
row.setLeading(new Avatar("Ada Lovelace", photo));
var people = new AvatarGroup(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"), new Avatar("Alan Turing"));
```
