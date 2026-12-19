package app.songyuan.hertz;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppPolicyTest {
    private static final String DATA="private activity info\n"+
        "    fpsconfig mTopApps={tv.danmaku.bili=60, com.android.camera=60, com.map.test=60}\r\n"+
        "    fpsconfig mVideoApps(60):{com.ss.android.ugc.aweme, tv.danmaku.bili}\n"+
        "    fpsconfig mCustomApps={com.test.disabled=60}\n"+
        "    fpsconfig mPrivGames={com.game.test=144}\n"+
        "    fpsconfig mDefaultGameApp(60):{}\n"+
        "    fpsconfig mIsCustomFpsSwitch=true\n"+
        "    fpsconfig mIsCustom=false\n"+
        "    fpsconfig mIsWhiteFpsList=false\n"+
        "    fpsconfig mHighestFpsSwitch=false\n";
    private AppPolicy parse(String data){return AppPolicy.read(new String[]{AppPolicy.extract(data),"185","false"});}
    @Test public void ruleVersusSwitch(){
        AppPolicy p=parse(DATA);
        assertEquals("允许高刷",p.customLabel("tv.danmaku.bili"));
        assertEquals("视频 60 Hz",p.summary("tv.danmaku.bili"));
        assertTrue(p.limited("com.ss.android.ugc.aweme"));
        assertTrue(p.limited("com.map.test"));
        assertFalse(p.limited("com.test.disabled"));
        assertEquals("关闭高刷",p.customLabel("com.test.disabled"));
        assertEquals("系统未列限帧",p.summary("com.other"));
        assertEquals("游戏 144 Hz",p.summary("com.game.test"));
        assertEquals("单独管理",p.customLabel("com.android.camera"));
    }
    @Test public void activeCustom(){
        AppPolicy p=parse(DATA.replace("mIsCustom=false","mIsCustom=true"));
        assertFalse(p.limited("com.ss.android.ugc.aweme"));
        assertEquals("系统 60 Hz",p.summary("tv.danmaku.bili"));
    }
    @Test public void unknownNotOn(){
        assertNull(parse(""));
        assertNull(parse(DATA.replace("mCustomApps","old")));
        assertNull(parse(DATA+DATA));
        assertNull(parse(DATA.replace("mTopApps={","mTopApps=[")));
        assertNull(parse(DATA.replace("mIsCustom=false","mIsCustom=bad")));
        assertNull(AppPolicy.read(null));
        assertEquals("系统策略未知",parse(DATA.replace("mIsWhiteFpsList=false","mIsWhiteFpsList=true")).summary("com.other"));
        assertFalse(AppPolicy.extract(DATA).contains("private"));
    }
    @Test public void separateRegistration(){
        String now="32|a.b=185,c.d=120";
        assertEquals("跃频 185 Hz",AppPolicy.applied("a.b",now,"32|a.b=185"));
        assertEquals("其他 120 Hz",AppPolicy.applied("c.d",now,"32|c.d=185"));
        assertEquals("登记已失效",AppPolicy.applied("a.b","33|","32|a.b=185"));
        assertEquals("登记未知",AppPolicy.applied("a.b",null,"32|a.b=185"));
        assertEquals("未登记",AppPolicy.applied("c.d","33|",""));
    }
    @Test public void videoFlag(){
        AppPolicy p=AppPolicy.read(new String[]{AppPolicy.extract(DATA),"185","true"});
        assertFalse(p.limited("com.ss.android.ugc.aweme"));
        assertEquals("系统 60 Hz",p.summary("tv.danmaku.bili"));
    }
}
