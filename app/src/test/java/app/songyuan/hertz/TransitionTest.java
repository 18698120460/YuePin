package app.songyuan.hertz;

import org.junit.Test;
import static org.junit.Assert.*;

public class TransitionTest {
    @Test public void switchesAreIndependentAcrossAllModes(){
        boolean[] flags={false,true};
        for(int mode:new int[]{RatePolicy.DIRECT,RatePolicy.VIDEO,RatePolicy.EXTERNAL,RatePolicy.NATIVE})
        for(boolean fixed:flags)for(boolean apps:flags)for(boolean animate:flags){
            RatePolicyTest m=new RatePolicyTest();
            SceneTableTest scenes=new SceneTableTest();
            boolean video=mode==RatePolicy.VIDEO, nat=mode==RatePolicy.NATIVE;
            String[] original=video?m.initial:m.base;
            String next=apps?scenes.two:"", sw=fixed?"null/1":null, fb=nat?"null":null;
            assertEquals("OK",scenes.table.change("",next,185,()->m.policy.apply(
                    185,original,false,mode,false,animate,animate?"-1":null,0,fixed,sw,false,fb,false)));
            assertEquals(animate?"185":"-1",m.port.plugin());
            assertEquals(animate?1:0,m.port.pluginWrites);
            assertEquals(fixed?"0/0":"null/1",m.port.switching());
            assertEquals(apps?next:scenes.boot,scenes.current());
            assertTrue(RatePolicy.matches(m.port.s,185,mode,animate));
            assertEquals("OK",scenes.table.change(next,next,185,()->m.policy.apply(
                    185,original,true,mode,video,!animate,"-1",animate?185:0,fixed,sw,fixed,fb,nat)));
            assertEquals(animate?"-1":"185",m.port.plugin());
            assertEquals(fixed?"0/0":"null/1",m.port.switching());
            assertEquals(apps?next:scenes.boot,scenes.current());
            assertTrue(RatePolicy.matches(m.port.s,185,mode,!animate));
            assertEquals("OK",m.policy.restore(original,animate?null:"-1",animate?0:185,0,sw,fb));
            assertArrayEquals(m.fresh,m.port.s);
            assertEquals("OK",scenes.table.clear(next,""));
            assertEquals(scenes.boot,scenes.current());
        }
    }
    @Test public void preserveExactRequests(){
        RatePolicyTest m=new RatePolicyTest();
        SceneTableTest scenes=new SceneTableTest();
        ExactTableTest exact=new ExactTableTest();
        String caps=scenes.boot+ExactTableTest.GAME+"=144", owned=ExactTableTest.OWN;
        assertEquals("OK",exact.table.change("",owned,caps,()->scenes.table.change("",caps,185,
                ()->m.policy.apply(185,m.base,false,RatePolicy.NATIVE,false,true,"-1",0,false,null,false,"null",false))));
        assertEquals("185",m.port.plugin());
        assertEquals(caps,scenes.current());
        assertEquals(ExactTableTest.GAME+",144",exact.raw);
    }
    @Test public void panelFailureRollsBackPluginAndList(){
        RatePolicyTest m=new RatePolicyTest();
        SceneTableTest scenes=new SceneTableTest();
        m.port.wrongPanel=true;
        String result=scenes.table.change("",scenes.two,185,()->m.policy.apply(
                185,m.base,false,RatePolicy.NATIVE,false,true,"-1",0,true,"null/1",false,"null",false));
        assertTrue(result,result.startsWith("BACK:"));
        assertArrayEquals(m.fresh,m.port.s);
        assertEquals("null/1",m.port.switching());
        assertEquals(scenes.boot,scenes.current());
    }
    @Test public void protectForeignValuesAndPermitManualReapply(){
        assertNotNull(RatePolicy.transitionProblem(true,185,"120",0,null));
        assertNotNull(RatePolicy.transitionProblem(false,185,"120",185,"-1"));
        assertNull(RatePolicy.transitionProblem(false,185,"120",0,null));
        assertNotNull(RatePolicy.transitionProblem(true,60,"-1",0,null));
        assertNotNull(RatePolicy.transitionProblem(true,165,"185",185,null));
        assertNull(RatePolicy.transitionProblem(true,185,"-1",185,"-1"));
        assertNull(RatePolicy.transitionProblem(true,165,"185",185,"0"));
    }
}
