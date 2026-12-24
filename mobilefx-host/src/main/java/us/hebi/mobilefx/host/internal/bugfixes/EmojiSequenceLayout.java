package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.PGFont;
import com.sun.javafx.scene.text.TextLayout;
import com.sun.javafx.scene.text.TextSpan;
import com.sun.javafx.text.GlyphLayout;
import com.sun.javafx.text.PrismTextLayout;
import com.sun.javafx.text.TextRun;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

/**
 * Emoji sequences (a family, a skin tone, a flag, a keycap) are drawn as separate parts. GlyphLayout.breakRuns()
 * (javafx.graphics com/sun/javafx/text/GlyphLayout.java:222-240, 326-333 in jfx 27) puts every emoji into a separate
 * simple run and leaves joiners, selectors, and keycaps in the runs of the text, so no shaper sees the whole sequence.
 * <p>
 * This fix creates a separate complex run for each grapheme that has several code points and contains an emoji, a
 * regional indicator, or a keycap. AndroidShapedLayout then shapes these runs. Not reported upstream yet. This only
 * fixes native images, and JVM runs keep the bug.
 * TODO: delete once jfx keeps an emoji grapheme in one run upstream.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
abstract class EmojiSequenceLayout extends GlyphLayout {

    @Override
    public int breakRuns(PrismTextLayout layout, char[] chars, int flags) {
        List<int[]> sequences = findEmojiSequences(chars);
        if (sequences.isEmpty()) {
            return super.breakRuns(layout, chars, flags);
        }
        RecordedRuns recorded = new RecordedRuns(layout);
        flags = super.breakRuns(recorded, chars, flags);
        sequences.removeIf(sequence -> !isInOneRun(recorded.runs, sequence));
        int next = 0;
        for (TextRun run : recorded.runs) {
            int start = run.getStart();
            int end = start + run.getLength();
            int at = start;
            while (next < sequences.size() && sequences.get(next)[0] < end) {
                int[] sequence = sequences.get(next);
                if (sequence[0] > at) {
                    layout.addTextRun(createPart(run, at, sequence[0], run.isComplex()));
                }
                if (sequence[0] >= start) {
                    layout.addTextRun(createPart(run, sequence[0], sequence[1], true));
                    flags |= TextLayout.FLAGS_HAS_COMPLEX;
                }
                at = Math.max(at, sequence[1]);
                if (sequence[1] > end) {
                    break;
                }
                next++;
            }
            if (at == start) {
                layout.addTextRun(run);
            } else if (at < end) {
                layout.addTextRun(createPart(run, at, end, run.isComplex()));
            }
        }
        return flags;
    }

    // Start and end of each grapheme that has several code points and contains an emoji, a regional indicator, or a
    // keycap
    private static List<int[]> findEmojiSequences(char[] chars) {
        List<int[]> sequences = new ArrayList<>();
        if (!hasEmoji(chars, 0, chars.length)) {
            return sequences;
        }
        BreakIterator graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(new String(chars));
        for (int start = graphemes.first(), end = graphemes.next(); end != BreakIterator.DONE;
             start = end, end = graphemes.next()) {
            if (Character.codePointCount(chars, start, end - start) > 1 && hasEmoji(chars, start, end)) {
                sequences.add(new int[]{start, end});
            }
        }
        return sequences;
    }

    private static boolean hasEmoji(char[] chars, int start, int end) {
        for (int i = start; i < end; ) {
            int codePoint = Character.codePointAt(chars, i, end);
            if (Character.isExtendedPictographic(codePoint) || codePoint == 0x20E3
                    || (codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF)) {
                return true;
            }
            i += Character.charCount(codePoint);
        }
        return false;
    }

    // False for a sequence across several text spans or directions
    private static boolean isInOneRun(List<TextRun> runs, int[] sequence) {
        TextRun first = null;
        for (TextRun run : runs) {
            if (run.getStart() < sequence[1] && run.getStart() + run.getLength() > sequence[0]) {
                if (first == null) {
                    first = run;
                } else if (run.getLevel() != first.getLevel() || run.getTextSpan() != first.getTextSpan()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static TextRun createPart(TextRun run, int start, int end, boolean complex) {
        return new TextRun(start, end - start, run.getLevel(), complex, 0, run.getTextSpan(), 0, false);
    }

    // The runs that GlyphLayout.breakRuns() makes for the layout
    private static final class RecordedRuns extends PrismTextLayout {

        RecordedRuns(PrismTextLayout layout) {
            super(0);
            this.layout = layout;
        }

        @Override
        public TextSpan[] getTextSpans() {
            return layout.getTextSpans();
        }

        @Override
        public PGFont getFont() {
            return layout.getFont();
        }

        @Override
        public int getDirection() {
            return layout.getDirection();
        }

        @Override
        public void addTextRun(TextRun run) {
            runs.add(run);
        }

        private final PrismTextLayout layout;
        private final List<TextRun> runs = new ArrayList<>();

    }

}
