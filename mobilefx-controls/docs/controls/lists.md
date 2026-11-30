# Lists

Rows with their groups and sections, scrolling, and the carousels, pagers, images and avatars that go into them.

Each picture shows iOS and Android, light and dark.

## ListItem

A list row with an optional leading node, a title over a muted subtitle, a trailing node such as a tag or a switch, several of them in an `HBox`, and an accessory at the end. The whole row is the touch target while it has an `onAction` handler or its `gestures()` are used, a plain row leaves the taps to its buttons, and a tap runs the tap of `gestures()` and fires `onAction`. `setContent` puts a node under the text, e.g. a slider or a progress bar, several of them in a `VBox`.

![ListItem](../images/controls/lists--disclosure-and-switch.png)

On iOS it is a UITableViewCell, with a gray highlight that fades after the release and a separator inset to the text. On Android it is Material 3's list item with the ripple and without dividers, unless the row or an ancestor has the style class `dividers`. The `DISCLOSURE` accessory is iOS's chevron of a row that opens a page and shows nothing on Android, `CHECKMARK` is a check in the accent and `DETAIL` an info button that fires `onDetail`.

```java
var row = new ListItem();
row.setTitle("Arm");
row.setSubtitle("3 modules");
row.setTrailing(new Tag(Tag.Kind.WARNING, "40 C"));
row.setAccessory(ListItem.Accessory.DISCLOSURE);
row.setOnAction(event -> shell.push(new ArmPage()));
```

## ListGroup

Rows under an optional header, inset from the sides with rounded outer corners: UITableView's inset grouped section on iOS and Compose's segmented list items on Android, as SwiftUI's `Section`. `setFooter` adds a muted text under the rows, which wraps. A page of groups goes into `Page.groupedScrollPane` for the grouped background.

```java
var robot = new ListGroup("Robot", ListItem.toggle("Connected", connected), new ListItem("Firmware", "1.4.2"));
robot.setFooter("Changes apply on the next start.");
page.setContent(Page.groupedScrollPane(new VBox(robot, about)));
```

## ListSection

The header of a section of rows, UITableView's section header and the header of Compose's lists. `setSticky(true)` pins it at the top of a scrolling pane until the next one pushes it up. As an item of a `ListView` its cell is no list item, so a tap on it selects nothing.

```java
var arms = new ListSection("Arms");
arms.setSticky(true);
rows.getChildren().addAll(arms, new ListItem("Arm 1"), new ListItem("Arm 2"));
```

## SectionIndex

A narrow strip of the sections' titles at the trailing edge of a list, UITableView's section index on iOS, where a tap or a drag along it picks the section under the finger, with a haptic for each new one. Android has none, so there it is a borrowed idiom in Material's type and colors. Given a `ScrollPane` and its `ListSection`s it jumps the pane to each header, given only titles it runs `onAction` with `getSelectedIndex()`. The app places it over the list's trailing edge.

```java
var index = new SectionIndex(scroll, arms, grippers, bases);
var indexed = new StackPane(scroll, index);
StackPane.setAlignment(index, Pos.CENTER_RIGHT);
```

![SectionIndex](../images/controls/lists--section-index.png)

## SwipeRow

A row that a finger drags to the left to uncover actions behind it, like the mail lists of both platforms. Let go past half of the actions or with a flick and it stays open, otherwise it goes back, and a tap on the open row closes it. So does a touch anywhere else: on iOS that is all the touch does, as in a UITableView, on Android it also taps or scrolls what it hit. A button in the row lets go of its press once the row swipes.

![SwipeRow](../images/controls/lists--swipe-and-reorder.png)

On iOS the row follows the finger past its actions, and let go past about half of its width it runs the first action, the one at the edge, like UIKit's full swipe. On iOS it settles with a spring that keeps the finger's speed, on Android in 200 ms on Material's standard curve. `ActionStyle.DESTRUCTIVE` draws an action red, a swipe action cannot be `DISABLED`. `setSwipeEnabled(false)` closes the row and ignores drags, e.g. while the list selects. `reset()` closes the row with its motion, `reset(false)` at once, e.g. in a list cell that takes another item.

```java
var swipe = new SwipeRow(row)
        .action(Icons.REFRESH, "Again", this::repeat)
        .action(Icons.CLOSE, "Delete", this::delete, ActionStyle.DESTRUCTIVE);
```

The actions are the lists `getActions()` and `getLeadingActions()` of `Action`, from the edge inwards, and `action` and `leadingAction` add to them. A change closes the row and the next swipe shows the new actions, as UIKit asks for a row's actions at each swipe, so an action can come and go with the state of what the row shows.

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

Pulling a list down past its top shows a refresh indicator, UIRefreshControl's plain spinner on iOS, whose spokes show one by one as the pull goes on, and Material's disc with an arrow on Android, and letting go past the threshold refreshes. The indicator follows the finger at half its speed. On iOS the list goes down with it, as under a UIRefreshControl, on Android the list stays where it is and the indicator comes down over it, as in a SwipeRefreshLayout.

The refresh returns false when it cannot run right now, and the second constructor's `busy` keeps the indicator turning until a longer refresh is done. The pull is a `StackPane` with the scroll pane and the indicator, and takes the place of the scroll pane in the layout, e.g. as the page's content. The scroll pane has its content already. A `ListView` goes in the same way, with the theme's list skin.

```java
var scroll = new ScrollPane(rows);
var pull = new PullToRefresh(scroll, this::refresh);
setContent(pull);
```

## ScrollPane and ListView

A plain `ScrollPane` gets `ScrollingScrollPaneSkin` and a plain `ListView` `ScrollingListViewSkin`, which a finger scrolls once a drag passes the touch slop, go on after the release as far and as long as the platform's fling, UIScrollView's on iOS and RecyclerView's on Android, and show a thin scroll bar only while they move. On iOS the bar is UIScrollView's indicator, a thumb of 3 pt that stays 3 pt off the edge, with no track behind it. On Android the fling is the one of AOSP's OverScroller, and a vendor's own lists on the same phone may differ, as One UI's go farther after a slow flick. A press during a fling stops it and is no tap, and a tap on a list cell selects it even when the finger moved a little.

Past an edge iOS has UIScrollView's rubber band and bounce, also for content shorter than the pane, and Android the stretch of Android 12's edge effect, only when the content overflows. A `ScrollPane` scrolls sideways when only its horizontal bar may show or when its content overflows only sideways, e.g. a plot in a page, and leaves a drag up or down to the page around it. A list inside a list of the same direction scrolls by itself while it overflows, a drag that starts at its end goes to the outer one, and a `TextArea` keeps its stock scrolling, since its drags select text. A pane whose drags the app handles itself, e.g. plots it pages through, goes without the finger scrolling with `Scrolling.ownsDrags(pane)`, before or after its skin is made.

On iOS a `ListView` looks like a plain UITableView, without a frame and with a line under each row that starts and ends at the margins like the text. On Android it keeps its outline and has no dividers. Its rows are as wide as the list, as UITableView's and LazyColumn's, so a long line ends in an ellipsis instead of pushing what trails it out of view. A cell that shows a `ListItem`, as its graphic or in a `SwipeRow`, takes the row's height and divider in place of the list's row height and line.

A row with an `onAction`, e.g. one that opens a page, takes no selection by itself, as Compose's clickable ListItem, so a tapped row is not still selected on the way back, and the `ListItem` shows the press. A row without one still selects.

`Scrolling.setOnEndReached(scroll, handler)` runs the handler once the scroll comes within one viewport of the end of its content, as React Native's onEndReached, e.g. to load the next page of a feed. It runs once per approach, again after the content got longer or the scroll came back, and also for a first page shorter than the screen. A `ListView` gets the same by its items with the theme's list skin, at a distance estimated from the rows that show.

`Scrolling.setOnStartReached(scroll, handler)` is its twin at the start, e.g. for a chat that loads older messages above. It runs once the scroll has left the start and comes within one viewport of it again, so a list or page that simply starts at its top does not run it, and again after more came in above. Items that come in above the rows in view leave those rows where they are, as Compose's LazyColumn keeps its first visible item, and a list whose rows stack from the end, as a chat's, counts from its start also when its rows are shorter than the list. A `ScrollPane` keeps its offset instead, so content added above moves what shows.

## Carousel

A row of items, e.g. image cards, that a finger scrolls sideways, Material 3's carousel on both platforms. `MULTI_BROWSE` shows large items from the start, then a medium and a small one, which grow and shrink as they scroll, `HERO` one large item and a small one, and both come to rest on an item. `UNCONTAINED` items have the same width and come to rest anywhere, after a flick as far on as a scrolling page of the platform. Each item is clipped to its shape, not scaled. iOS has no carousel of its own and gets this one with its radius and the paging of its scroll views. `indexProperty()` is the first large item and scrolls there when set.

```java
var carousel = new Carousel(cards);
carousel.setLayout(Carousel.Layout.HERO);
```

![Carousel](../images/controls/carousels--multi-browse.png)

## Pager

Pages as wide as the pager, one at a time, that a finger drags sideways onto the next, as Compose's `HorizontalPager` and the scroll style of UIPageViewController. A release comes to rest on the page before or after the finger, on iOS where a paged UIScrollView's deceleration would stop and on Android on in the direction of a flick or else on the nearer page, and either moves a page at most. `selectedIndexProperty()` is the page on screen and moves there when set or by `select`, on the same spring as after a release, in place with a cross-fade under `CROSS_FADE` and at once with animations `OFF`.

![Pager](../images/controls/carousels--pager-with-page-dots.png)

Unlike JavaFX's `Pagination`, which builds a page when it shows, every page stays in the scene at the full size and the ones out of sight are hidden, so e.g. the axes of plots on hidden pages keep up. `setPannable(false)` leaves sideways drags to the content, e.g. a plot that a finger scrubs, and the pages then move only by code. A `PageIndicator` shows the dots, and a screen reader reads the page that shows and scrolls a page at a time.

```java
var pager = new Pager(charts);
var dots = new PageIndicator(pager);
next.setOnAction(event -> pager.setSelectedIndex(pager.getSelectedIndex() + 1));
```

## ImageRegion

An image that fills a region, as UIImageView and Compose's Image, e.g. an item of a `Carousel` or a `Pager` or a tile of a photo grid. `CROP`, the default, scales it to fill the region and cuts it around its middle, and `FIT` fits it inside in the middle with the background around it. The corners follow the region's background radius. It has no size of its own and takes the one its parent or its pref size gives it, and until the image is loaded the background shows (`-color-image-region-bg`).

```java
var picture = new ImageRegion(product.picture());
picture.setContentScale(ImageRegion.ContentScale.FIT);
picture.setPrefHeight(160);
```

## Avatar

A person's picture in a circle, or without one the initials of their name on a tint, after Material 3's avatar and the iOS Contacts monogram: gray with white initials on iOS, Material's primary container on Android. The initials are those of the first and the last word of the name, or `initials` of the app's own, a short text such as a device's model ("T25"), and a screen reader says the name. A text of three letters takes the pseudo-class `:long`, which the theme gives a smaller type that fits the circle at each size.

![Avatar](../images/controls/avatars-and-tags--sizes-and-initials.png)

The tint is `-color-avatar-bg` with initials in `-color-avatar-fg`, which an app sets in its stylesheet or on one avatar. The property `colorByName` (`-mobile-color-by-name` in a stylesheet) picks one of the theme's eight tones by the name instead (`-color-avatar-1` to `-color-avatar-8` and their `-fg`), the same for the same name, while an app's own `-color-avatar-bg` still wins. `Avatar.Size` is `SMALL`, `MEDIUM` or `LARGE`, which the theme sizes.

An `AvatarGroup` overlaps its avatars, each with a ring of the background, and shows a "+N" avatar for the people past `maxShown`.

```java
row.setLeading(new Avatar("Ada Lovelace", photo));
var people = new AvatarGroup(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"), new Avatar("Alan Turing"));
```
