package my.edu.uitm.campusfind;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReportTest {
    @Test public void tagIsAnItemCodeNotAContactOrLink() {
        assertEquals("CF-DEMO-001", Report.safeTag(" cf-demo-001 "));
        assertEquals("", Report.safeTag("https://x.test"));
        assertEquals("", Report.safeTag("0123456789"));
        assertEquals("", Report.safeTag("TEL-0123456789"));
    }

    @Test public void captureRoundsCoordinatesBeforeSharing() {
        assertEquals(3.073, Report.coarse(3.073284), 0.00001);
        assertEquals(101.498, Report.coarse(101.497632), 0.00001);
    }

    @Test public void authoredTextRejectsCommonContactPatterns() {
        assertTrue(Report.hasContact("message me at user@example.test"));
        assertTrue(Report.hasContact("call 012-345 6789"));
        assertTrue(Report.hasContact("visit https://example.test"));
        assertFalse(Report.hasContact("Blue bottle near the library entrance"));
    }
}
