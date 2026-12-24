package us.hebi.mobile.incubator.notifications;

/**
 * The format of the records that are exchanged with the native code, for the notifications of MobileNotifications and
 * the messages of MobilePush. Each field consists of the length in chars, a colon, and the chars. Null is "-1:".
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
final class FieldCodec {

    static void appendField(StringBuilder records, String value) {
        if (value == null) {
            records.append("-1:");
        } else {
            records.append(value.length()).append(':').append(value);
        }
    }

    static String readField(String records, int[] at) {
        int colon = records.indexOf(':', at[0]);
        if (colon < 0) {
            throw new IllegalArgumentException("not a record at " + at[0]);
        }
        int length = Integer.parseInt(records.substring(at[0], colon));
        if (length < 0) {
            at[0] = colon + 1;
            return null;
        }
        at[0] = colon + 1 + length;
        return records.substring(colon + 1, at[0]);
    }

    private FieldCodec() {
    }

}
