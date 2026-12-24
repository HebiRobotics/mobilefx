/*
 * Adapted in parts from Compose Material 3's ClockFace and drawSelector, the onTap, rotateTo and moveSelector rules in
 * androidx (compose/material3/.../TimePicker.kt and tokens/TimePickerTokens.kt), Copyright 2023 The Android Open Source
 * Project, licensed under the Apache License, Version 2.0, http://www.apache.org/licenses/LICENSE-2.0
 */
package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Spring;

import java.util.ArrayList;
import java.util.List;

/**
 * Skin for a {@link ClockDial}. The numbers ("number") are on a ring of the dial ("face"), at a radius of 101 of 256 dp
 * like in Compose. On a 24-hour clock the hours 12 to 23 are on an inner ring at 69 of 256 dp.
 * <p>
 * The selector is on top of the numbers. It has a track ("track") from the dot in the middle ("center") to the handle
 * ("handle"). The numbers under the handle show in the text color of the handle ("selected-numbers").
 * <p>
 * The hours and the minutes cross-fade. The selector springs to a picked value and follows the finger during a drag. As
 * in Compose, there is no haptic tick for the values that it passes.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
class ClockDialSkin extends MotionSkin<ClockDial> {

    ClockDialSkin(ClockDial control) {
        super(control);
        face.getStyleClass().add("face");
        track.getStyleClass().add("track");
        center.getStyleClass().add("center");
        handle.getStyleClass().add("handle");
        for (var part : List.of(track, center, handle)) {
            part.setMouseTransparent(true);
        }
        getChildren().setAll(face, hours.numbers, minutes.numbers, track, center, handle, hours.selected, minutes.selected);
        Drag.install(face, new Drag.DragListener() {
            @Override
            public void onPressed(Point2D local) {
                press = local;
                dragging = false;
            }

            @Override
            public void onDragged(Point2D local) {
                if (!dragging && local.distance(press) > Gestures.TOUCH_SLOP) {
                    dragging = true;
                }
                if (dragging) {
                    pick(local, false);
                    hand.set(computeNearestTurn(computeDegrees(local)));
                }
            }

            @Override
            public void onReleased() {
                if (dragging) {
                    dragging = false;
                    hand.animateTo(computeNearestTurn(valueDegrees()));
                    getSkinnable().setShowingMinutes(true);
                } else if (press != null) {
                    pick(press, true);
                    hand.animateTo(computeNearestTurn(valueDegrees()));
                    scheduleSwitchToMinutes();
                }
                press = null;
            }
        });
        hand = createAnimatedValue(SPRING, Motion.MEDIUM, Motion.STANDARD, Motion.Token.DEFAULT_SPATIAL, 0.05, degrees -> layoutHand());
        fade = createAnimatedValue(FADE_SPRING, Motion.MEDIUM, Interpolator.LINEAR, Motion.Token.DEFAULT_EFFECTS, 0.002, this::crossFade);
        hand.set(valueDegrees());
        fade.set(control.isShowingMinutes() ? 1 : 0);
        crossFade(fade.get());
        update();
        registerChangeListener(control.hourProperty(), obs -> updateFromValue());
        registerChangeListener(control.minuteProperty(), obs -> updateFromValue());
        registerChangeListener(control.use24HourProperty(), obs -> {
            update();
            hand.set(computeNearestTurn(valueDegrees()));
        });
        registerChangeListener(control.showingMinutesProperty(), obs -> {
            switchSoon.stop();
            fade.animateTo(control.isShowingMinutes() ? 1 : 0);
            hand.animateTo(computeNearestTurn(valueDegrees()));
            update();
        });
    }

    @Override
    public void dispose() {
        switchSoon.stop();
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + face.prefWidth(-1) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + face.prefHeight(-1) + bottomInset;
    }

    // the size of the face, because the touch targets of the numbers stick out of a small dial
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        size = Math.min(width, height);
        centerX = x + width / 2;
        centerY = y + height / 2;
        face.resizeRelocate(snapPositionX(centerX - size / 2), snapPositionY(centerY - size / 2), snapSizeX(size), snapSizeY(size));
        hours.layout();
        minutes.layout();
        layoutHand();
    }

    // like CircularLayout in Compose, the numbers are centered on the ring and go clockwise from 12 o'clock
    private void place(Label number, double radius, int index, int count) {
        double angle = 2 * Math.PI * index / count;
        double numberWidth = Math.max(number.minWidth(-1), number.prefWidth(-1));
        double numberHeight = Math.max(number.minHeight(-1), number.prefHeight(-1));
        number.resizeRelocate(centerX + radius * Math.sin(angle) - numberWidth / 2, centerY - radius * Math.cos(angle) - numberHeight / 2,
                numberWidth, numberHeight);
    }

    // like drawSelector in Compose, the track ends at the edge of the handle
    private void layoutHand() {
        double angle = Math.toRadians(hand.get());
        double radius = ringRadius();
        double handleRadius = Skins.computeWidth(handle) / 2;
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        double handleX = centerX + radius * sin;
        double handleY = centerY - radius * cos;
        handle.resizeRelocate(handleX - handleRadius, handleY - handleRadius, 2 * handleRadius, 2 * handleRadius);
        track.setStartX(centerX);
        track.setStartY(centerY);
        track.setEndX(centerX + (radius - handleRadius) * sin);
        track.setEndY(centerY - (radius - handleRadius) * cos);
        double dot = Skins.computeWidth(center);
        center.resizeRelocate(centerX - dot / 2, centerY - dot / 2, dot, dot);
        for (var each : List.of(hours, minutes)) {
            each.clip.setCenterX(handleX);
            each.clip.setCenterY(handleY);
            each.clip.setRadius(handleRadius);
        }
    }

    private double ringRadius() {
        var control = getSkinnable();
        boolean inner = control.isUse24Hour() && !control.isShowingMinutes() && control.getHour() >= 12;
        return size * (inner ? INNER_RATIO : OUTER_RATIO);
    }

    private void crossFade(double minutesShown) {
        hours.numbers.setOpacity(1 - minutesShown);
        hours.selected.setOpacity(1 - minutesShown);
        minutes.numbers.setOpacity(minutesShown);
        minutes.selected.setOpacity(minutesShown);
        // screen readers can't reach the hidden ring
        hours.numbers.setVisible(minutesShown < 1);
        minutes.numbers.setVisible(minutesShown > 0);
    }

    // Picks the value at a point of the dial by the rules of Compose (onTap, rotateTo, moveSelector). For hours it is
    // the nearest hour. On a 24-hour clock the inner ring is within 74 of 256 dp of the middle. For minutes a tap picks
    // the nearest multiple of five, and a drag picks any minute. Both are then rounded to the minute step.
    private void pick(Point2D local, boolean tap) {
        var control = getSkinnable();
        double degrees = computeDegrees(local);
        int before = control.isShowingMinutes() ? control.getMinute() : control.getHour();
        picking = true;
        if (control.isShowingMinutes()) {
            int round = tap ? 5 : 1;
            int minute = (int) Math.round(degrees / 6 / round) * round % 60;
            int step = control.getMinuteStep();
            control.setMinute((int) Math.round((double) minute / step) * step % 60);
        } else {
            int hour = (int) Math.round(degrees / 30) % 12;
            boolean afternoon = control.isUse24Hour()
                    ? local.distance(centerX, centerY) < size * MAX_DISTANCE_RATIO
                    : control.getHour() >= 12;
            control.setHour(hour + (afternoon ? 12 : 0));
        }
        picking = false;
        if ((control.isShowingMinutes() ? control.getMinute() : control.getHour()) != before) {
            layoutHand();
        }
        update();
    }

    // switches to the minutes 100 ms after a tap on an hour, like in Compose
    private void scheduleSwitchToMinutes() {
        if (getSkinnable().isShowingMinutes()) {
            return;
        }
        if (isAnimated()) {
            switchSoon.setOnFinished(event -> getSkinnable().setShowingMinutes(true));
            switchSoon.playFromStart();
        } else {
            getSkinnable().setShowingMinutes(true);
        }
    }

    // a value set from outside, such as by the text fields, moves the selector without motion
    private void updateFromValue() {
        if (!picking && !dragging) {
            hand.set(computeNearestTurn(valueDegrees()));
        }
        update();
    }

    // clockwise from 12 o'clock
    private double computeDegrees(Point2D local) {
        double degrees = Math.toDegrees(Math.atan2(local.getX() - centerX, centerY - local.getY()));
        return degrees < 0 ? degrees + 360 : degrees;
    }

    private double valueDegrees() {
        var control = getSkinnable();
        return control.isShowingMinutes() ? control.getMinute() * 6 : control.getHour() % 12 * 30;
    }

    // the same angle, but on the shorter way from the current position of the selector
    private double computeNearestTurn(double degrees) {
        double current = hand == null ? 0 : hand.get();
        double difference = ((degrees - current) % 360 + 540) % 360 - 180;
        return current + difference;
    }

    private void update() {
        var control = getSkinnable();
        boolean use24Hour = control.isUse24Hour();
        for (var each : List.of(hours, minutes)) {
            for (int i = 0; i < each.values.size(); i++) {
                int value = each.values.get(i);
                boolean inner = each.ofHours && i >= 12;
                // like toLocalString of ClockText without padding, with 12 for the first hour of a 12-hour clock
                String text = String.format("%d", each.ofHours && !use24Hour && value == 0 ? 12 : value);
                var number = each.labels.get(i);
                number.setText(text);
                each.copies.get(i).setText(text);
                number.setVisible(!inner || use24Hour);
                each.copies.get(i).setVisible(!inner || use24Hour);
                int spoken = each.ofHours && !use24Hour && value == 0 ? 12 : value;
                number.setAccessibleText(Messages.format(!each.ofHours ? "time.minute-suffix" : use24Hour ? "time.hour-24h-suffix" : "time.hour-suffix", spoken));
                number.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    }

    // Like isTheSelectedValue in Compose. For hours it is the hour, which can be in either half of the day on a 12-hour
    // clock. For minutes it is the nearest multiple of five.
    private boolean isSelected(boolean hoursFace, int value) {
        var control = getSkinnable();
        if (!hoursFace) {
            return value == Math.round(control.getMinute() / 5f) * 5 % 60;
        }
        return control.isUse24Hour() ? value == control.getHour() : value == control.getHour() % 12;
    }

    // A tap on a value with a screen reader, which reads the value as "9 o'clock" and whether it is picked.
    private void fire(boolean hoursFace, int value) {
        var control = getSkinnable();
        picking = true;
        if (hoursFace) {
            control.setHour(control.isUse24Hour() ? value : value + (control.getHour() >= 12 ? 12 : 0));
        } else {
            int step = control.getMinuteStep();
            control.setMinute((int) Math.round((double) value / step) * step % 60);
        }
        picking = false;
        hand.animateTo(computeNearestTurn(valueDegrees()));
        update();
        if (hoursFace) {
            scheduleSwitchToMinutes();
        }
    }

    // the numbers of the hours or the minutes, and copies of them in the color of the handle that are clipped to the
    // handle
    private class DialNumbers {

        DialNumbers(boolean hours) {
            this.ofHours = hours;
            numbers.getStyleClass().add("numbers");
            selected.getStyleClass().add("selected-numbers");
            selected.setClip(clip);
            selected.setMouseTransparent(true);
            numbers.setMouseTransparent(true);
            for (int i = 0; i < (hours ? 24 : 12); i++) {
                int value = hours ? i : i * 5;
                values.add(value);
                var number = new Label() {
                    @Override
                    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                        if (attribute == AccessibleAttribute.SELECTED) {
                            return isSelected(hours, value);
                        }
                        return super.queryAccessibleAttribute(attribute, parameters);
                    }

                    @Override
                    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                        if (action == AccessibleAction.FIRE) {
                            fire(hours, value);
                        } else {
                            super.executeAccessibleAction(action, parameters);
                        }
                    }
                };
                number.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
                var copy = new Label();
                copy.setAccessibleRole(AccessibleRole.NODE);
                for (var label : List.of(number, copy)) {
                    label.getStyleClass().add("number");
                    label.setAlignment(Pos.CENTER);
                }
                labels.add(number);
                copies.add(copy);
            }
            numbers.getChildren().setAll(labels);
            selected.getChildren().setAll(copies);
        }

        void layout() {
            for (int i = 0; i < labels.size(); i++) {
                boolean inner = i >= 12;
                double radius = size * (inner ? INNER_RATIO : OUTER_RATIO);
                place(labels.get(i), radius, i % 12, 12);
                place(copies.get(i), radius, i % 12, 12);
            }
        }

        final boolean ofHours;
        final Group numbers = new Group();
        final Group selected = new Group();
        final Circle clip = new Circle();
        final List<Integer> values = new ArrayList<>();
        final List<Label> labels = new ArrayList<>();
        final List<Label> copies = new ArrayList<>();

    }

    private final Region face = new Region();
    private final Line track = new Line();
    private final Region center = new Region();
    private final Region handle = new Region();
    private final DialNumbers hours = new DialNumbers(true);
    private final DialNumbers minutes = new DialNumbers(false);
    private final AnimatedValue hand;
    private final AnimatedValue fade;
    private final PauseTransition switchSoon = new PauseTransition(SWITCH_DELAY);
    private Point2D press;
    private boolean dragging;
    // whether the skin is setting the value, because it then moves the selector itself
    private boolean picking;
    private double size;
    private double centerX;
    private double centerY;

    // OuterCircleToSizeRatio, InnerCircleToSizeRatio, and MaxDistance of the 256 dp dial in Compose
    private static final double OUTER_RATIO = 101.0 / 256;
    private static final double INNER_RATIO = 69.0 / 256;
    private static final double MAX_DISTANCE_RATIO = 74.0 / 256;
    private static final Duration SWITCH_DELAY = Duration.millis(100);
    // the DefaultSpatial and DefaultEffects springs of the standard scheme in Compose, also used on iOS, which has no
    // dial
    private static final Spring SPRING = Motion.Token.DEFAULT_SPATIAL.getSpring(MobileTheme.AndroidMotion.STANDARD, false);
    private static final Spring FADE_SPRING = Motion.Token.DEFAULT_EFFECTS.getSpring(MobileTheme.AndroidMotion.STANDARD, false);

}
