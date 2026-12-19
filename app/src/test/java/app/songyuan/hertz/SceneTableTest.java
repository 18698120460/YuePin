package app.songyuan.hertz;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneTableTest implements SceneTable.Port {
    final Map<String,Integer> live=new TreeMap<>();
    String boot="32|";
    int calls,failAt=-1;
    boolean ignored;
    final SceneTable table=new SceneTable(this);
    final String two=SceneTable.desired(boot,SceneTable.DEFAULTS,185);
    public String current(){return boot+SceneTable.encode(live);}
    public void setScene(String name,int hz)throws Exception{
        if(++calls==failAt)throw new Exception();
        if(ignored)return;
        if(hz==-1)live.remove(name);else live.put(name,hz);
    }
    String change(String previous,String desired){return table.change(previous,desired,185,()->"OK");}
    @Test public void dumpsys(){
        assertEquals(boot,SceneTable.snapshot("32","  mRefreshRatePackages: {}\nnext"));
        assertEquals(two,SceneTable.snapshot("32","prefix\n    mRefreshRatePackages: {tv.danmaku.bili=185.0, com.ss.android.ugc.aweme=185.0}\nnext"));
        for(String bad:new String[]{"missing","mRefreshRatePackages: {x=2}","mRefreshRatePackages: {a.b=185.5}","mRefreshRatePackages: {a.b=1,a.b=2}"}){
            assertThrows(IllegalArgumentException.class,()->SceneTable.snapshot("32",bad));
        }
    }
    @Test public void validate(){
        for(String bad:new String[]{"","x=0","powerkeeper=0","mimotion=0","a.b=40","a.b=185;","x.y=-1"}){
            assertThrows(IllegalArgumentException.class,()->SceneTable.desired(boot,bad,185));
        }
    }
    @Test public void perAppRates(){
        assertEquals("32|a.b=90,c.d=165,e.f=165",SceneTable.desired(boot,"c.d=0,a.b=90,e.f=185",165));
        assertEquals("OK",change("",two));
        assertTrue(SceneTable.present(two,current()));
        String one=boot+"tv.danmaku.bili=120";
        assertEquals("OK",change(two,one));assertEquals(one,current());
        assertEquals("OK",change(one,""));assertEquals(boot,current());
    }
    @Test public void noRepeatedWrites(){
        change("",two);change(two,two);assertEquals(2,calls);
        live.remove("tv.danmaku.bili");assertFalse(SceneTable.present(two,current()));
        change(two,two);assertEquals(3,calls);
    }
    @Test public void foreignEntry(){
        live.put("tv.danmaku.bili",185);
        assertTrue(change("",two).startsWith("STOP"));
        assertEquals(0,calls);
        live.put("tv.danmaku.bili",120);live.put("other.app",60);
        assertTrue(change(two,two).startsWith("STOP"));
        assertEquals("OK",table.clear(two,""));assertEquals(0,calls);
        assertEquals(2,live.size());
    }
    @Test public void afterBoot(){
        change("",two);boot="33|";
        assertFalse(SceneTable.present(two,current()));
        assertEquals("OK",table.clear(two,""));assertEquals(2,live.size());
        live.clear();assertTrue(change(two,two).startsWith("STOP"));
        assertEquals("OK",change(two,"33|tv.danmaku.bili=165"));
    }
    @Test public void partialFailure(){
        failAt=2;
        assertTrue(change("",two).startsWith("STOP"));assertTrue(live.isEmpty());
        ignored=true;
        assertTrue(change("",two).startsWith("STOP"));assertTrue(live.isEmpty());
    }
    @Test public void rollbackOnGlobalFailure(){
        change("",two);
        assertEquals("BACK:test",table.change(two,"32|tv.danmaku.bili=144",185,()->"BACK:test"));
        assertEquals(two,current());
        failAt=calls+3;
        assertTrue(table.change(two,"",185,()->"BACK:test").startsWith("KEEP"));
        assertEquals("OK",table.clear(two,""));assertTrue(live.isEmpty());
    }
    @Test public void interruptedSwitch(){
        live.put("tv.danmaku.bili",165);live.put("com.ss.android.ugc.aweme",185);
        live.put("other.app",144);
        assertEquals("OK",table.clear(two,boot+"tv.danmaku.bili=165"));
        assertEquals("32|other.app=144",current());
    }
    @Test public void migratePluginOnlyOnConfirmation(){
        RatePolicyTest mock=new RatePolicyTest();
        assertEquals("OK",mock.policy.apply(185,mock.base,false,0,false,true,"-1",0));
        assertEquals("185",mock.port.plugin());
        assertEquals("OK",table.change("",two,185,()->mock.policy.apply(185,mock.base,true,0,false,false,"-1",185)));
        assertEquals("-1",mock.port.plugin());
        assertEquals(two,current());
        assertEquals("OK",mock.policy.restore(mock.base,null,0,0));
        assertEquals("OK",table.clear(two,""));
        assertArrayEquals(mock.fresh,mock.port.s);
    }
}
