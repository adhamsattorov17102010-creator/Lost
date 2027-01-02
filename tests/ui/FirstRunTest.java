package app.lost.offline;

import android.content.*;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import java.io.*;
import java.nio.file.Files;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w320dp-h594dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FirstRunTest {
    void waitFor(int ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }
    @Test public void noBuiltInTracksAndFirstImport() throws Exception {
        ShadowMediaPlayer.setMediaInfoProvider(source -> new ShadowMediaPlayer.MediaInfo(120000, 5));
        var svc=Robolectric.buildService(Music.class).create();
        Music m=svc.get();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
            new ComponentName(m,Music.class),m.onBind(new Intent()));
        var c=Robolectric.buildActivity(Lost.class).setup();
        Lost a=c.get();
        waitFor(80);
        assertTrue(m.q.songs.isEmpty());
        assertTrue(m.q.hidden.isEmpty());
        assertNull(m.current());
        assertNull(m.player);
        assertEquals(1,a.tabRow.getChildCount());
        assertEquals("Add your first song",a.title.getText().toString());
        ScreenTest.draw(a.sky,"first-run");
        a.play.performClick();
        Intent picker=Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.getAction());
        Uri uri=Uri.parse("content://lost.test/first");
        byte[] input=new byte[65549];
        new Random(35).nextBytes(input);
        var resolver=Shadows.shadowOf(m.getContentResolver());
        var cursor=new org.robolectric.fakes.RoboCursor();
        cursor.setColumnNames(Collections.singletonList("_display_name"));
        cursor.setResults(new Object[][]{{"First.wav"}});
        resolver.setCursor(uri,cursor);
        resolver.registerInputStream(uri,new ByteArrayInputStream(input));
        a.onActivityResult(44,Lost.RESULT_OK,new Intent().setData(uri));
        for (int i=0; m.busy && i<500; i++) { Thread.sleep(10); waitFor(10); }
        waitFor(100);
        a.refresh();
        assertEquals(1,m.q.songs.size());
        assertEquals("First",m.current().name);
        assertArrayEquals(input,Files.readAllBytes(m.getFileStreamPath(m.current().key).toPath()));
        a.list.getChildAt(0).performClick();
        waitFor(100);
        assertTrue(m.playing());
        m.pause();
        a.edit(m.current(),"remove",0,"");
        assertNull(m.current());
        assertTrue(m.shown.songs.isEmpty());
        assertEquals(1,m.shown.hidden.size());
        a.edit(m.shown.hidden.get(0),"restore",0,"");
        waitFor(100);
        assertEquals("First",m.current().name);
        m.exit(); c.pause().stop().destroy(); svc.destroy();
    }
}
