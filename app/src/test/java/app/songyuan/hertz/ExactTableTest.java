package app.songyuan.hertz;

import org.junit.Test;
import static org.junit.Assert.*;

public class ExactTableTest implements ExactTable.Port {
    String raw="null";
    int writes;
    boolean fail,ignore;
    final ExactTable table=new ExactTable(this);
    static final String GAME="com.tencent.tmgp.sgame", CAP="29|"+GAME+"=144", OWN="N|"+GAME+"=144";
    public String readExact(){return raw;}
    public void writeExact(String s)throws Exception{
        writes++;
        if(fail)throw new Exception();
        if(!ignore)raw=s;
    }
    String change(String before,String after){
        return table.change(before,after,CAP,()->"OK");
    }
    @Test public void addReapplyRemove(){
        assertEquals(OWN,ExactTable.desired("",GAME+"=144",raw));
        assertEquals("OK",change("",OWN));
        assertEquals(GAME+",144",raw);
        assertTrue(ExactTable.present(OWN,raw));
        assertEquals("OK",change(OWN,OWN));
        assertEquals(1,writes);
        assertEquals("OK",change(OWN,""));
        assertEquals("null",raw);
        assertFalse(ExactTable.present(OWN,raw));
    }
    @Test public void originalEmpty(){
        raw="";
        String saved=ExactTable.desired("",GAME+"=144",raw);
        assertEquals("OK",change("",saved));
        assertEquals("OK",table.clear(saved,""));
        assertEquals("",raw);
        assertEquals("OK",table.clear(saved,""));
        assertEquals(2,writes);
    }
    @Test public void preservesOtherEntriesAndOrder(){
        String foreign="other.pkg,90.0;world.app, 72;";
        raw=foreign;
        assertEquals("OK",change("",OWN));
        assertEquals(foreign+GAME+",144;",raw);
        raw+="new.app,120;";
        assertEquals("OK",table.clear(OWN,""));
        assertEquals(foreign+"new.app,120;",raw);
    }
    @Test public void conflictingOwner(){
        raw=GAME+",144";
        assertTrue(change("",OWN).startsWith("STOP:"));
        raw=GAME+",120";
        assertTrue(change(OWN,OWN).startsWith("STOP:"));
        assertEquals("OK",table.clear(OWN,""));
        assertEquals(GAME+",120",raw);
        assertEquals(0,writes);
    }
    @Test public void rejectUnknownOrMismatched(){
        for(String s:new String[]{"x,144","app.test,abc","a.b,144;a.b,120","a.b,144.5","a.b,144;echo 0","a.b=120"}){
            raw=s;
            assertTrue(change("",OWN).startsWith("STOP:"));
            assertEquals(0,writes);
        }
        raw="null";
        assertTrue(change("","N|"+GAME+"=185").startsWith("STOP:"));
        assertTrue(change("","N|"+GAME+"=145").startsWith("STOP:"));
        assertTrue(table.change("",OWN,"",()->"OK").startsWith("STOP:"));
        assertEquals(0,writes);
    }
    @Test public void interruptionAcrossReboot(){
        String pending="N|"+GAME+"=165,x.y=120";
        raw=GAME+",165;x.y,120;foreign.app,90";
        assertEquals("OK",table.clear(OWN,pending));
        assertEquals("foreign.app,90",raw);
        raw=GAME+",144";
        assertEquals("OK",table.clear(OWN,pending));
        assertEquals("null",raw);
        raw=GAME+",144";
        assertEquals("OK",table.clear("",OWN));
        assertEquals("null",raw);
    }
    @Test public void failedWritesAndRollback(){
        raw="other.app,120";
        fail=true;
        assertTrue(change("",OWN).startsWith("STOP:"));
        fail=false;ignore=true;
        assertTrue(change("",OWN).startsWith("STOP:"));
        ignore=false;
        assertEquals("BACK:test",table.change("",OWN,CAP,()->"BACK:test"));
        assertEquals("other.app,120",raw);
        assertTrue(table.change("",OWN,CAP,()->{fail=true;return "STOP:test";}).startsWith("KEEP:"));
        fail=false;
        assertEquals("OK",table.clear("",OWN));
        assertEquals("other.app,120",raw);
    }
    @Test public void concurrentChangePreserved(){
        String result=table.change("",OWN,CAP,()->{raw+=";new.app,60";return "BACK:test";});
        assertTrue(result.startsWith("KEEP:"));
        assertEquals("OK",table.clear("",OWN));
        assertEquals("new.app,60",raw);
    }
    @Test public void capsAndExactRollbackTogether(){
        SceneTableTest caps=new SceneTableTest();
        String scenes="32|"+GAME+"=144";
        assertEquals("BACK:test",table.change("",OWN,scenes,()->
                caps.table.change("",scenes,185,()->"BACK:test")));
        assertEquals("null",raw);
        assertTrue(caps.live.isEmpty());
        assertEquals("OK",table.change("",OWN,scenes,()->caps.change("",scenes)));
        assertEquals(GAME+",144",raw);
        assertEquals(scenes,caps.current());
        assertEquals("OK",table.change(OWN,"",scenes,()->caps.change(scenes,scenes)));
        assertEquals("null",raw);
        assertEquals(scenes,caps.current());
    }
    @Test public void autoSwitchRequired(){
        assertTrue(ExactTable.canSwitch("null/1"));
        assertTrue(ExactTable.canSwitch("2/2"));
        for(String s:new String[]{null,"0/0","null/0","1/0","3/3","bad/1"})
            assertFalse(ExactTable.canSwitch(s));
    }
}
