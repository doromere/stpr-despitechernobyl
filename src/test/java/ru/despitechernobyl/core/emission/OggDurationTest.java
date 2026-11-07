package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.junit.Test;
import ru.despitechernobyl.Reference;

public class OggDurationTest {

    private static byte[] read(String sound) throws Exception {
        try (InputStream in = OggDurationTest.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/sounds/" + sound + ".ogg")) {
            assertNotNull(sound + " not found", in);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    @Test
    public void readsLengthOfRealFiles() throws Exception {
        // удар нарезан ровно на 4.5 секунды; вступление (26.2 с минус тишина в начале) около 25.7 с, петля гула 20 с (21.5 минус шов 1.5)
        assertEquals(4.5, OggDuration.seconds(read("emission_hit")), 0.05);
        double intro = OggDuration.seconds(read("emission_intro"));
        assertTrue("intro length " + intro, intro > 24.0 && intro < 27.0);
        assertEquals(20.0, OggDuration.seconds(read("emission_wave")), 0.1);
    }

    @Test
    public void notAnOggGivesMinusOne() {
        assertEquals(-1.0, OggDuration.seconds(null), 0.0);
        assertEquals(-1.0, OggDuration.seconds(new byte[10]), 0.0);
        assertEquals(-1.0, OggDuration.seconds(new byte[2000]), 0.0);
    }
}
