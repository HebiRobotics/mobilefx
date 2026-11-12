package us.hebi.mobilefx.host;

import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileRoot;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop window's title defaults to the app class's name
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class MobileApplicationTest {

    @Test
    public void desktopTitleIsTheClassName() {
        assertEquals("Notes", new Notes().desktopTitle());
    }

    private static class Notes implements MobileApplication {
        @Override
        public void start(MobileRoot root) {
        }
    }

}
