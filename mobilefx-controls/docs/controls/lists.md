# Lists

Lists show rows of content that users can scroll, select, and swipe. Carousels and pagers show content side by side instead, and images and avatars are used in both.

Each picture shows iOS and Android, light and dark.

## ListItem

_ListItem_ is a list row with a title and an optional subtitle. The code below creates a row that opens a page:

```java
var row = new ListItem();
row.setTitle("Arm");
row.setSubtitle("3 modules");
row.setTrailing(new Tag(Tag.Kind.WARNING, "40 C"));
row.setAccessory(ListItem.Accessory.DISCLOSURE);
row.setOnAction(event -> shell.push(new ArmPage()));
```

![ListItem](../images/controls/lists--disclosure-and-switch.png)

A row has several places for other nodes. An `HBox` or a `VBox` can hold more than one:

- `setLeading` adds a node before the text.
- `setTrailing` adds a node after the text, such as a tag or a switch.
- `setContent` adds a node below the text, such as a slider or a progress bar.
- `setAccessory` adds a standard symbol at the end. `DISCLOSURE` is the chevron for rows that open a page, which only shows on iOS. `CHECKMARK` is a check in the accent color. `DETAIL` is an info button that calls `onDetail`.

The whole row reacts to touch if it has an `onAction` handler or if the app uses `gestures()`. Otherwise only the buttons inside the row react.

On iOS a row looks like a UITableViewCell, with a gray highlight while pressed and a separator that starts at the text. On Android it is the list item of Material 3 with a ripple. Android shows no dividers, unless the row or a parent has the style class `dividers`.

### Selecting several rows

`setCheckable(true)` turns on the selection mode of a row. A mark at the start of the row then shows whether the row is `checked`, and a tap on the row toggles it:

```java
for (var row : rows) {
    row.setCheckable(selecting);
}
var picked = rows.stream().filter(ListItem::isChecked).toList();
```

On iOS the mark is the circle that lists show in edit mode, and on Android it is a check box. Checked rows are tinted like selected rows on both platforms. Screen readers read the row as a single check box.

The app has to hide the accessories and the trailing buttons during this mode if they should not show.

## ListGroup

_ListGroup_ shows rows in a box with rounded corners and an optional header, similar to Section in SwiftUI. It matches the inset grouped section of UITableView on iOS and the segmented list items of Compose on Android. `setFooter` adds a small text below the rows:

```java
var robot = new ListGroup("Robot", ListItem.toggle("Connected", connected), new ListItem("Firmware", "1.4.2"));
robot.setFooter("Changes apply on the next start.");
page.setContent(Page.createGroupedScrollPane(new VBox(robot, about)));
```

Keep the property passed to `ListItem.toggle`, here `connected`, in a field of the app. The row only holds a weak reference to it, so a property in a local variable stops updating after a garbage collection.

`Page.createGroupedScrollPane` creates a scroll pane with the background color for a page of groups. For long lists, use a `ListView` of `ListItem` rows with the style class `grouped`, which looks the same.

## ListSection

_ListSection_ is a header above a section of rows, similar to the section header of UITableView. With `setSticky(true)` the header stays at the top while the rows scroll, until the next header pushes it away:

```java
var arms = new ListSection("Arms");
arms.setSticky(true);
rows.getChildren().addAll(arms, new ListItem("Arm 1"), new ListItem("Arm 2"));
```

A `ListSection` can also be an item of a `ListView`. A tap on the header does not select anything.

## SectionIndex

_SectionIndex_ is a narrow strip of section titles at the edge of a list, like the section index of UITableView. A tap or a drag along the strip jumps to the section under the finger, with haptic feedback for each new section. Android has no native section index, so it shows the same strip in the font and colors of Material.

The app places the strip on top of the list, for example with a `StackPane`:

```java
var index = new SectionIndex(scroll, arms, grippers, bases);
var indexed = new StackPane(scroll, index);
StackPane.setAlignment(index, Pos.CENTER_RIGHT);
```

![SectionIndex](../images/controls/lists--section-index.png)

This example has a `ScrollPane` and the `ListSection` headers inside it, so the strip scrolls to the headers automatically. For other lists, create the strip with only the titles. It then calls `onAction` for each new section, and `getSelectedIndex()` returns the index of the title.

## SwipeRow

_SwipeRow_ is a row with actions behind it, similar to the rows in mail apps. Users drag the row to the side to reach the actions:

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

_PullToRefresh_ refreshes a list when the user pulls it down past the top. It is a `StackPane` around a `ScrollPane` or a `ListView`, and it takes the place of the scroll pane in the layout:

```java
var scroll = new ScrollPane(rows);
var pull = new PullToRefresh(scroll, this::reload);
setContent(pull);
// when the reload is done
pull.setRefreshing(false);
```

The scroll pane needs to have its content before it is passed to `PullToRefresh`. A `ListView` needs to use the list skin of the theme.

The indicator depends on the platform:

- iOS: the spinner of UIRefreshControl, with spokes that appear one by one during the pull. The list moves down with the spinner.
- Android: the disc with an arrow of SwipeRefreshLayout. The list stays in place, and the disc moves down on top of it.

The indicator moves at half the speed of the finger.

### Ending the refresh

The type of the refresh action determines how long the indicator turns:

- `Runnable`: the indicator turns until the app calls `setRefreshing(false)`. This is similar to endRefreshing in UIRefreshControl and setRefreshing(false) in SwipeRefreshLayout.
- `BooleanSupplier`: the indicator turns once. The supplier returns false if it can't refresh right now. A third constructor parameter `busy` keeps the indicator turning until the refresh is done. `setRefreshing(false)` ends the refresh early.

Note that a lambda with a single boolean expression, such as `() -> items.setAll(load())`, selects the `BooleanSupplier` version, so the indicator only turns once. Curly braces select the `Runnable` version: `() -> { items.setAll(load()); }`.

## ScrollPane and ListView

_ScrollPane_ and _ListView_ are the JavaFX controls for content that is larger than the screen. They can be scrolled with a finger and move like the native ones, using `ScrollingScrollPaneSkin` and `ScrollingListViewSkin`.

| | iOS | Android |
|---|---|---|
| Fling | UIScrollView | RecyclerView, with the OverScroller of AOSP |
| Past an edge | rubber band and bounce, even if the content is shorter than the pane | the stretch effect of Android 12, only if the content is larger than the pane |
| Scroll bar | the indicator of UIScrollView, a 3 pt thumb without a track that is 3 pt away from the edge | a thin bar |
| Rows of a `ListView` | a plain UITableView, without a frame and with a line below each row | an outline around the list, without dividers |

The scroll bar only shows while the content moves. A press during a fling stops the fling and does not count as a tap. On Android the lists of some vendors move differently, for example lists in One UI go farther after a slow flick.

A `ScrollPane` scrolls sideways if only the horizontal bar is allowed, or if the content is only too wide but not too tall, such as a plot in a page. Vertical drags then go to the page around it.

### Nested scrolling

A list inside another list with the same direction scrolls by itself if the content is larger than the list. The platforms differ once the inner list is at the end:

- iOS: a new drag that starts there scrolls the outer list.
- Android: the inner list keeps the drag and passes the remaining motion to the outer list, like nested scrolling in Compose.

A `TextArea` works the same way. It scrolls the text first, and the page once the text is at the end.

For a pane that handles drags itself, such as plots with custom paging, `Scrolling.claimDrags(pane)` turns off the finger scrolling. It can be called at any time.

### Rows and selection

The rows of a `ListView` are as wide as the list, so long lines end in an ellipsis instead of pushing trailing content out of view. If a cell shows a `ListItem`, either as the graphic or inside a `SwipeRow`, the cell uses the height and the divider of the `ListItem`.

A tap on a cell selects it, even if the finger moved a little. However, a `ListItem` with an `onAction` handler does not get selected, because it typically opens a page and should not still be selected when the user comes back. The clickable ListItem in Compose works the same way.

### Loading more content

`Scrolling.setOnEndReached(scroll, handler)` runs the handler when the scroll position comes close to the end, for example to load the next page of a feed. It is similar to onEndReached in React Native.

- The handler runs once the end is less than one viewport away. This includes a first page that is shorter than the screen.
- It runs again after the content grew, or after the user scrolled away and came back.
- For a `ListView` the distance is estimated from the visible rows.

`Scrolling.setOnStartReached(scroll, handler)` does the same for the start, for example for a chat that loads older messages. It does not run for content that is at the start when it first shows. The user has to scroll away from the start first.

When a `ListView` gets new items above the visible rows, the visible rows stay in place, like in a LazyColumn in Compose. A `ScrollPane` keeps the scroll offset instead, so new content above moves the visible content down.

### Chats

`Scrolling.setStackFromEnd(list, true)` aligns the rows with the end of a list, like stackFromEnd on Android. If there are only a few rows, they are at the bottom of the list. New rows at the end stay in view until the user scrolls away.

`Scrolling.atEndProperty(list)` tells whether the last row is visible, for example to hide a button that jumps to the latest message. It only works together with `setStackFromEnd` and is always true for other lists.

With these lists, the handler of `setOnStartReached` also runs if there are not enough rows to scroll.

### Reordering rows

`ListReorder.setReorderable(list, true)` shows a grip at the end of each row of a `ListView`. Users can drag the grip to move the row, and the item moves in the list of items when the finger lifts. The items have to be a modifiable list. This is similar to the reorder control of UITableView. Compose has no counterpart, so Android shows a Material drag handle.

## Carousel

_Carousel_ is a row of items that scrolls sideways, such as image cards. It is the carousel of Material 3 on both platforms, because iOS has none. On iOS it uses the corner radius and the paging of iOS:

```java
var carousel = new Carousel(cards);
carousel.setLayout(Carousel.Layout.HERO);
```

![Carousel](../images/controls/carousels--multi-browse.png)

There are three layouts:

- `MULTI_BROWSE` shows large items at the start, followed by a medium and a small one. The items grow and shrink as they scroll. This is the default.
- `HERO` shows one large item and a small one.
- `UNCONTAINED` shows items with the same width that can stop anywhere, like in a native scroll view.

The first two layouts always stop at an item. The content of an item gets clipped to the shape of the item, and is not scaled.

`selectedIndexProperty()` is the index of the first large item. Setting it scrolls to that item.

## Pager

_Pager_ shows one page at a time, and users drag sideways to get to the next page. It is similar to HorizontalPager in Compose and to the scroll style of UIPageViewController. The code below adds a `PageIndicator`, which shows the dots, and a button for the next page:

```java
var pager = new Pager(charts);
var dots = new PageIndicator(pager);
next.setOnAction(event -> pager.setSelectedIndex(pager.getSelectedIndex() + 1));
```

![Pager](../images/controls/carousels--pager-with-page-dots.png)

A swipe never moves by more than one page. On iOS the pager stops where a paged UIScrollView would. On Android it moves one page in the direction of a flick, or otherwise to the closer page.

`selectedIndexProperty()` is the index of the visible page. Setting it moves to that page with the same spring as after a swipe. With `CROSS_FADE` animations the pages fade instead, and with animations `OFF` the page changes immediately.

`setPannable(false)` turns off the swiping, for example for a plot that needs sideways drags. The pages then only change from code, with the arrow keys, or by sideways scrolling with a mouse or trackpad.

All pages stay in the scene at the full size, and the pages out of view are hidden. This way the axes of a plot on a hidden page keep updating, for example. In contrast, the `Pagination` control of JavaFX creates a page when it shows. Screen readers read the visible page and scroll one page at a time.

## ImageRegion

_ImageRegion_ shows an image that is scaled to the size of the region, similar to UIImageView in UIKit and Image in Compose. It is useful for items of a `Carousel` or a `Pager`, or for a grid of photos:

```java
var picture = new ImageRegion(product.picture());
picture.setContentMode(ImageRegion.ContentMode.FIT);
picture.setPrefHeight(160);
```

- `CROP` fills the region and crops the image around the center. This is the default.
- `FIT` shows the whole image in the center, with the background around it.

The region does not take a size from the image, so the size has to come from the parent or from the pref size. The corners follow the background radius of the region. The background color `-color-image-region-bg` shows until the image is loaded.

## Avatar

_Avatar_ shows the picture of a person in a circle, or the initials if there is no picture:

```java
row.setLeading(new Avatar("Ada Lovelace", photo));
var people = new AvatarGroup(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"), new Avatar("Alan Turing"));
```

![Avatar](../images/controls/avatars-and-tags--sizes-and-initials.png)

The initials are the first letters of the first and the last word of the name. `initials` sets a different text with up to three letters, such as the model of a device ("T25"). Screen readers read the name.

The `Avatar.Size` is `SMALL`, `MEDIUM`, or `LARGE`, and the theme defines the actual sizes. A text with three letters gets the pseudo-class `:long`, so the theme can use a smaller font that fits into the circle.

### Colors

On iOS avatars are gray with white initials, like in the Contacts app. On Android they use the primary container color of Material 3. The colors can be changed in a stylesheet or on a single avatar with `-color-avatar-bg` and `-color-avatar-fg`.

The property `colorByName`, or `-mobile-color-by-name` in a stylesheet, picks one of eight colors based on the name (`-color-avatar-1` to `-color-avatar-8`, each with a `-fg` color for the initials). The same name always gets the same color. A custom `-color-avatar-bg` has priority over these colors.

### AvatarGroup

_AvatarGroup_ shows avatars that overlap, each with a ring in the background color. It shows at most `maxShown` avatars, which is 4 by default. If there are more people, the last avatar shows the number of the remaining ones, such as "+3".
