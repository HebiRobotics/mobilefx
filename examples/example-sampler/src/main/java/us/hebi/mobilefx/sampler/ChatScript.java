package us.hebi.mobilefx.sampler;

import javafx.scene.image.Image;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * The Chat demo's history: a lab with a Rosie and a Tready asking HEBI Support over three days, and the three days
 * before, which load at the top
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class ChatScript {

    static List<Message> createMessages() {
        return new ChatScript()
                .setDay(-2)
                .addOwnMessage("9:12", "hi! quick question about our Rosie")
                .addOwnMessage("9:12", "we're adding a yaw estimate to the base odometry, the omni wheels slip a lot on our lab floor")
                .addOwnMessage("9:13", "can we use the IMU in the wheel modules for that or do we need a separate one?")
                .addSupportMessage("9:16", "Hi! Every module has one, no need for an extra IMU")
                .addSupportMessage("9:16", "Accelerometer and gyro, plus an orientation from the pose filter on the module")
                .addOwnMessage("9:17", "nice. the wheels spin though, doesn't that mess it up?")
                .addSupportMessage("9:18", "No, the IMU sits in the housing, not on the output. It moves with the base")
                .addOwnMessage("9:18", "ah ok that makes sense")
                .addOwnMessage("9:19", "so I just take gyro z?")
                .addSupportMessage("9:21", "Depends on how the module is mounted. Z is along the output shaft, so on Rosie's wheels it's horizontal")
                .addSupportMessage("9:21", "Base yaw will show up on x or y of the module")
                .addSupportMessage("9:22", "Easiest is to turn the base by hand with the monitor app open and see which one moves")
                .addOwnMessage("9:24", "haha ok, trying it")
                .addOwnMessage("9:31", "it's y on all three, but the sign is flipped on one of them")
                .addSupportMessage("9:32", "That one's mounted the other way around. Flip it in your code and you're good")
                .addOwnMessage("9:33", "👍")
                .addOwnMessage("9:35", "and the orientation, can I use that for yaw directly?")
                .addSupportMessage("9:37", "Roll and pitch yes. Yaw drifts, there's nothing in there to correct the heading")
                .addSupportMessage("9:37", "For odometry I'd integrate the gyro rate yourself and fuse it with the wheels")
                .addOwnMessage("9:38", "makes sense, we have the wheel encoders anyway")
                .addOwnMessage("9:41", "what rate can I get feedback at? the controller runs at 100 Hz right now")
                .addSupportMessage("9:43", "100 Hz is the group default. You can set feedback_frequency higher, up to 1 kHz")
                .addSupportMessage("9:43", "For odometry 200 Hz is usually plenty")
                .addOwnMessage("9:44", "and all three wheels come in at the same time?")
                .addSupportMessage("9:45", "Yes, the group syncs them. You get one feedback with all modules in it")
                .addOwnMessage("9:46", "perfect, thanks")
                .addOwnMessage("13:05", "back again 🙂")
                .addOwnMessage("13:05", "trying to find out where it slips. is there a good way to record a run?")
                .addSupportMessage("13:08", "Start a log on the group. group.start_log() in Python writes a .hebilog in the background at the feedback rate")
                .addSupportMessage("13:08", "stop_log() when you're done")
                .addOwnMessage("13:10", "is that every field or do I pick?")
                .addSupportMessage("13:11", "Everything in feedback. IMU, positions, velocities, efforts, temperatures")
                .addOwnMessage("13:12", "cool")
                .addOwnMessage("13:40", "got one. 4 minutes of driving around the table")
                .addOwnMessage("13:41", "how do I open it?")
                .addSupportMessage("13:43", "hebi.util.load_log() in Python and then go through the feedback")
                .addSupportMessage("13:43", "Or open it in the monitor app, View Log plots it right away")
                .addPhoto(false, "13:44", "monitor-log.jpg")
                .addSupportMessage("13:44", "That one's from an arm, yours will have the three wheels")
                .addOwnMessage("13:46", "oh nice, didn't know the app could do that")
                .addOwnMessage("13:47", "can I get it into MATLAB too? my colleague does the analysis")
                .addSupportMessage("13:49", "Convert Log in the app gives you CSV or MAT. The MAT file loads straight into MATLAB")
                .addOwnMessage("13:50", "great")
                .addOwnMessage("14:22", "found it. one wheel lifts a little when the arm reaches out to the side")
                .addOwnMessage("14:22", "the velocity jumps and the effort drops to almost nothing")
                .addSupportMessage("14:25", "Good find. Effort comes from the spring inside the actuator, so with no load on the wheel it drops right away")
                .addOwnMessage("14:26", "we'll move the battery to the other side and try again")
                .addSupportMessage("14:27", "Sounds like a plan")
                .setDay(-1)
                .addOwnMessage("10:02", "morning! different topic, the arm on the Rosie")
                .addOwnMessage("10:03", "when I push on the gripper while it holds a pose it feels kind of soft. is that normal?")
                .addOwnMessage("10:03", "the students want it stiffer for a pick task")
                .addSupportMessage("10:06", "Morning! Some give is normal, there's a real spring in each actuator")
                .addSupportMessage("10:07", "With Strategy 4 the position gains act like a second spring on top of it. Position error times P is the torque it asks for")
                .addOwnMessage("10:08", "so P is basically stiffness?")
                .addSupportMessage("10:08", "Pretty much, in Nm per radian")
                .addSupportMessage("10:09", "The effort loop underneath then winds up the real spring until it sees that torque")
                .addOwnMessage("10:11", "so a virtual spring in series with a physical one")
                .addSupportMessage("10:11", "Exactly. You feel both, and the virtual one is usually the softer of the two")
                .addOwnMessage("10:12", "where do I see P?")
                .addSupportMessage("10:14", "Gains tab in the monitor app")
                .addPhoto(false, "10:14", "monitor-gains.jpg")
                .addSupportMessage("10:15", "That's a wrist, the bigger joints will have more")
                .addOwnMessage("10:18", "can I change it while our code is running the arm?")
                .addSupportMessage("10:20", "Yes. The app is its own process with its own connection, your program won't notice it's there")
                .addSupportMessage("10:20", "Change P, press Send and you feel the difference right away")
                .addOwnMessage("10:21", "and the sliders?")
                .addSupportMessage("10:22", "Those won't do anything while your code is commanding. The module ignores other command sources while a command is active")
                .addOwnMessage("10:22", "good, I was worried about that")
                .addOwnMessage("10:35", "doubled P on shoulder and elbow, way better")
                .addOwnMessage("10:36", "it buzzes a bit now when it's holding though")
                .addSupportMessage("10:38", "Go back down until the buzz is gone, then a little lower. Low gains pay off once it starts touching things")
                .addOwnMessage("10:52", "found a spot where it's quiet and still a lot stiffer")
                .addOwnMessage("10:53", "does it stay like that after a power cycle?")
                .addSupportMessage("10:55", "Not unless you persist it. There's a Persist sends switch in the app, or save to a file and send that at startup")
                .addSupportMessage("10:55", "I'd go with the file, then it's in your repo with everything else")
                .addOwnMessage("10:56", "yes, we have two Rosies so that's easier anyway")
                .addOwnMessage("10:57", "any way to send the file without clicking through the app for each one?")
                .addSupportMessage("10:59", "hebi-config sends a gains file to modules by name from the command line")
                .addOwnMessage("11:00", "perfect, that goes into our startup script")
                .addOwnMessage("11:02", "one more. effort P in your screenshot is tiny compared to position P, should I touch that too?")
                .addSupportMessage("11:05", "I'd leave the effort gains near the defaults, they're tuned to the spring")
                .addOwnMessage("11:06", "ok won't touch them")
                .addOwnMessage("11:06", "thanks, the students are happy 😄")
                .addSupportMessage("11:07", "Glad to hear!")
                .setDay(0)
                .addOwnMessage("8:41", "hey, field question this time")
                .addOwnMessage("8:41", "we took the Tready out to the hill behind the building")
                .addPhoto(true, "8:42", "tready.png")
                .addOwnMessage("8:43", "the arm is fine on flat ground but on the slope it sags going up and pushes too hard going down")
                .addSupportMessage("8:47", "Morning! How do you do the gravity compensation?")
                .addOwnMessage("8:49", "our own loop, get_grav_comp_efforts with gravity at (0, 0, -9.81)")
                .addOwnMessage("8:49", "copied it from an older example")
                .addSupportMessage("8:51", "That's it then. Your code assumes down is straight down from the base")
                .addSupportMessage("8:51", "True on flat ground, on the hill the base is tilted and the torques are off by the slope")
                .addOwnMessage("8:52", "oh. of course")
                .addOwnMessage("8:52", "never had that on the Rosie")
                .addSupportMessage("8:53", "Rosie stays on flat floors 🙂")
                .addOwnMessage("8:54", "so how do I tell it where down is?")
                .addSupportMessage("8:57", "Take the orientation from the first module of the arm. The pose filter knows where down is, also while you're driving")
                .addSupportMessage("8:57", "Rotate it into the arm's base frame and use that instead of the fixed vector")
                .addSupportMessage("8:58", "The kinematics page in the docs has the snippet")
                .addSupportMessage("8:59", "Or switch to the Arm API. Its gravity compensation plugin does exactly that on every update")
                .addOwnMessage("9:01", "we were going to move to the Arm API anyway")
                .addOwnMessage("9:01", "does it need anything in the config?")
                .addSupportMessage("9:03", "It reads the first module by default. imu_feedback_index points it at another one")
                .addOwnMessage("9:05", "the first one is right at the base, should be fine")
                .addOwnMessage("9:31", "ported it, much better")
                .addOwnMessage("9:31", "holds its pose on the slope now, both ways")
                .addOwnMessage("9:32", "still drifts a tiny bit when I let go of the controller")
                .addSupportMessage("9:34", "Some drift is normal, the torque sensing isn't perfect. It shouldn't run away though")
                .addOwnMessage("9:35", "no, a few mm. totally fine for us")
                .addOwnMessage("9:36", "does it matter if the robot is bouncing over grass?")
                .addSupportMessage("9:39", "Not much. The filter fuses the gyro so short bumps don't throw it off")
                .addSupportMessage("9:39", "If you only need it while standing still, the accelerometer alone also works, it's mostly gravity then")
                .addOwnMessage("9:41", "good to know")
                .addOwnMessage("15:12", "last one for today, promise")
                .addOwnMessage("15:12", "saw this robot on your website")
                .addPhoto(true, "15:13", "inchworm.jpg")
                .addOwnMessage("15:13", "what actuators are those? they look different from ours")
                .addSupportMessage("15:16", "Those are H-Series. Sealed, and geared more traditionally, so no series elastic spring like in your T-Series")
                .addSupportMessage("15:16", "That one's built for nuclear inspection, so sealed matters a lot there")
                .addOwnMessage("15:18", "makes sense")
                .addOwnMessage("15:18", "does the gravity thing work the same way on it? it walks around upside down half the time")
                .addSupportMessage("15:21", "Same idea as on your Tready. Whichever end is attached is the base, and the IMUs tell you where down is")
                .addOwnMessage("15:22", "cool. not for us right now, the Tready keeps us busy 😄")
                .addOwnMessage("15:22", "thanks for all the help this week!")
                .addSupportMessage("15:23", "Anytime. Send a video of the Tready on the hill 🙂")
                .addOwnMessage("15:24", "will do!")
                .messages;
    }

    /**
     * The messages of a day before the first of messages(), 1 for the day just before, up to {@link #OLDER_DAYS}
     */
    static List<Message> createOlderMessages(int days) {
        return switch (days) {
            case 1 -> new ChatScript()
                    .setDay(-3)
                    .addOwnMessage("10:02", "hey, our Rosie arrived today 🎉")
                    .addOwnMessage("10:02", "everything boots, but the monitor app says two modules have old firmware")
                    .addSupportMessage("10:05", "Congrats! Select them in the app and hit Update Firmware, it takes a minute per module")
                    .addOwnMessage("10:06", "do I need to unplug anything?")
                    .addSupportMessage("10:07", "No, just keep the power on until it's done")
                    .addOwnMessage("10:15", "done, all green now")
                    .addSupportMessage("10:16", "Great, have fun with it")
                    .messages;
            case 2 -> new ChatScript()
                    .setDay(-4)
                    .addOwnMessage("14:20", "hi, is our order on its way? it's the Rosie kit")
                    .addSupportMessage("14:31", "Hi! It shipped this morning, you should have the tracking email")
                    .addOwnMessage("14:33", "found it, thanks")
                    .addOwnMessage("14:34", "anything we should prepare before it arrives?")
                    .addSupportMessage("14:36", "Install the monitor app and the Python API, and give the modules a free subnet on the lab network")
                    .addOwnMessage("14:37", "will do")
                    .messages;
            default -> new ChatScript()
                    .setDay(-5)
                    .addOwnMessage("11:00", "hello! we're a university lab looking at the Rosie for a mobile manipulation course")
                    .addSupportMessage("11:04", "Hi, happy to help! What would you like to know?")
                    .addOwnMessage("11:05", "can students program it in Python?")
                    .addSupportMessage("11:06", "Yes, Python, C++ and MATLAB all work, and there are examples for Rosie in each")
                    .addOwnMessage("11:08", "perfect, we'll put in the order this week")
                    .messages;
        };
    }

    private ChatScript setDay(int value) {
        day = value;
        return this;
    }

    private ChatScript addOwnMessage(String time, String text) {
        messages.add(new Message(day, true, parseMinute(time), text, null, Delivery.READ));
        return this;
    }

    private ChatScript addSupportMessage(String time, String text) {
        messages.add(new Message(day, false, parseMinute(time), text, null, Delivery.READ));
        return this;
    }

    private ChatScript addPhoto(boolean own, String time, String file) {
        messages.add(new Message(day, own, parseMinute(time), null, SamplePhotos.loadPhoto(file), Delivery.READ));
        return this;
    }

    private static int parseMinute(String time) {
        int colon = time.indexOf(':');
        return Integer.parseInt(time.substring(0, colon)) * 60 + Integer.parseInt(time.substring(colon + 1));
    }

    static final int OLDER_DAYS = 3;

    private final List<Message> messages = new ArrayList<>();
    private int day;

    private static Image unused;

}
