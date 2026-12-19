package app.songyuan.hertz;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppRulesTest {
    static final String GAME="com.tencent.tmgp.sgame";
    @Test public void legacyAndDraftRoundTrip(){
        AppRules draft=new AppRules("a.b=0,"+GAME+"=144");
        assertEquals(AppRules.SYSTEM,draft.mode("other.app"));
        assertEquals(AppRules.LIMIT,draft.mode("a.b"));
        assertEquals(AppRules.LIMIT,draft.mode(GAME));
        assertEquals("",draft.requests());
        assertNull(draft.problem(185,true));
        draft.set(GAME,AppRules.EXACT,144);
        AppRules copy=new AppRules(draft.encode());
        assertEquals(AppRules.EXACT,copy.mode(GAME));
        assertEquals(GAME+"=144",copy.requests());
        assertEquals("32|a.b=185,"+GAME+"=144",SceneTable.desired("32|",copy.limits(),185));
        copy.set(GAME,AppRules.LIMIT,0);
        assertEquals("a.b=0,"+GAME+"=0",copy.encode());
        copy.set(GAME,AppRules.SYSTEM,0);
        assertEquals("a.b=0",copy.encode());
        copy.set("a.b",AppRules.SYSTEM,0);
        assertEquals("",copy.encode());
    }
    @Test public void noSilentExactClipping(){
        AppRules r=new AppRules(SceneTable.DEFAULTS);
        for(int hz:RatePolicy.RATES){
            r.set(GAME,AppRules.EXACT,hz);
            assertNull(r.problem(185,false));
            assertNotNull(r.problem(185,true));
            if(hz>90)assertNotNull(r.problem(90,false));
            assertEquals(GAME+"="+hz,new AppRules(r.encode()).requests());
        }
        r.set(GAME,AppRules.LIMIT,185);
        assertNull(r.problem(120,false));
        assertEquals((Integer)120,SceneTable.entries(SceneTable.desired("22|",r.limits(),120)).get(GAME));
    }
    @Test public void invalidEntries(){
        for(String s:new String[]{"a.b=144|a.b=120","a.b=144|c.d=144","a.b=0|a.b=0","a.b=142","a.b=185|a.b=185|"})
            assertThrows(IllegalArgumentException.class,()->new AppRules(s));
        AppRules r=new AppRules("");
        assertThrows(IllegalArgumentException.class,()->r.set(GAME,AppRules.EXACT,0));
        for(int i=0;i<128;i++)r.set("app.test"+i,AppRules.LIMIT,0);
        assertThrows(IllegalArgumentException.class,()->r.set(GAME,AppRules.EXACT,144));
        r.set("app.test0",AppRules.EXACT,144);
        assertEquals(128,r.caps.size());
    }
}
