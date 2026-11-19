package us.hebi.mobilefx.sampler;

import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.AvatarGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Tag;

import static us.hebi.mobilefx.sampler.SamplerPages.avatar;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Avatars, an avatar group and status tags in rows
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class AvatarsPage {

    static Region create() {
        return joined(new ListSection("Avatars"), avatars(), new ListSection("Tags in rows"), tagRows());
    }

    // rows with their state at the end: one warm, one in fault and one switched off
    private static Region tagRows() {
        var shoulder = new ListItem("Row", "OK and warning tags");
        shoulder.setTrailing(new HBox(6, new Tag(Tag.Kind.OK, "OK"), new Tag(Tag.Kind.WARNING, "40 °C")));
        var elbow = new ListItem("Row", "Error tag");
        elbow.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
        var wrist = new ListItem("Row", "Muted tag");
        wrist.setTrailing(new Tag(Tag.Kind.MUTED, "OFF"));
        var content = new VBox(shoulder, elbow, wrist);
        return content;
    }

    // a robot lab's robots and actuators with their pictures and a new robot with its initials: the sizes, a robot's
    // row, and a stack of more robots than it shows
    private static Region avatars() {
        var small = avatar("Tready");
        small.setSize(Avatar.Size.SMALL);
        var large = avatar("Rosie");
        large.setSize(Avatar.Size.LARGE);
        var initials = new Avatar("Mobile Base");
        initials.setColorByName(true);
        initials.setSize(Avatar.Size.LARGE);
        var sizes = new HBox(16, small, avatar("Maggie"), large, initials);
        sizes.setAlignment(Pos.CENTER_LEFT);
        var actuators = new HBox(16);
        for (String name : SamplePhotos.ACTUATORS) {
            actuators.getChildren().add(avatar(name));
        }
        var robot = new ListItem("Treadward", "Avatar in a row");
        robot.setAccessory(ListItem.Accessory.DISCLOSURE);
        robot.setLeading(avatar("Treadward"));
        var group = new AvatarGroup(SamplePhotos.captions().stream().map(SamplerPages::avatar).toArray(Avatar[]::new));
        return column(
                section("Avatar, small, medium, large and initials colored by name"), sizes,
                section("Avatar of an actuator"), actuators,
                section("Avatar in a ListItem"), robot,
                section("AvatarGroup, six avatars"), group);
    }

    private AvatarsPage() {
    }

}
