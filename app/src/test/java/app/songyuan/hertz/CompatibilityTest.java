package app.songyuan.hertz;

import org.junit.Test;
import static org.junit.Assert.*;

public class CompatibilityTest {
    @Test public void familyDoesNotDependOnModelOrBuild(){
        assertTrue(Compatibility.xiaomi("Xiaomi","OTHER"));
        assertTrue(Compatibility.xiaomi("unknown","REDMI"));
        assertTrue(Compatibility.xiaomi("Poco","unknown"));
        assertFalse(Compatibility.xiaomi("unknown","NOT_XIAOMI"));
    }
    @Test public void displayZeroModesOnly(){
        assertArrayEquals(new int[]{60,90,120},Compatibility.parseModes(
                "Refresh Rate: 120.00 Hz\nRefresh Rate: 59.94 Hz\nRefresh Rate: 90 Hz\n"+
                "Refresh Rate: 120 Hz\nAlternative Refresh Rates: [185]"));
        assertArrayEquals(RatePolicy.RATES,Compatibility.modes(60,90,120,144,165,185));
        assertArrayEquals(new int[]{60},Compatibility.modes(60));
        assertArrayEquals(new int[]{60,90},Compatibility.modes(89.99f,60,59.94f));
    }
    @Test public void unknownDoesNotEnableBlindWrites(){
        assertNull(Compatibility.parseModes("Unknown command"));
        assertNull(Compatibility.modes());
        assertNotNull(Compatibility.problem(null,185,0,""));
        assertNotNull(Compatibility.problem(Compatibility.modes(48,72),60,0,""));
        assertNotNull(Compatibility.problem(Compatibility.modes(60,120),185,0,""));
    }
    @Test public void nativeNeedsTransitionMode(){
        int[] high=Compatibility.modes(90,120,144);
        assertNull(Compatibility.problem(high,144,RatePolicy.DIRECT,""));
        assertNotNull(Compatibility.problem(high,144,RatePolicy.NATIVE,""));
        assertNull(Compatibility.problem(high,120,RatePolicy.NATIVE,""));
        assertNull(Compatibility.problem(Compatibility.modes(60,144),144,RatePolicy.NATIVE,""));
    }
    @Test public void unsupportedPerAppRequestRejected(){
        int[] modes=Compatibility.modes(60,120,165);
        assertNotNull(Compatibility.problem(modes,165,0,"32|a.b=144"));
        assertNull(Compatibility.problem(modes,165,0,"32|a.b=120"));
    }
    @Test public void noScenarioServiceStillAllowsDirect(){
        RatePolicyTest fixture=new RatePolicyTest();
        RatePolicyTest.Fake phone=fixture.new Fake(){
            public int mirim(){return RatePolicy.NO_MIRIM;}
        };
        RatePolicy policy=new RatePolicy(phone);
        phone.s[5]="null";
        String[] old=fixture.base.clone();old[5]="null";
        assertEquals("OK",policy.apply(120,old,false,RatePolicy.DIRECT,false,false,null,0));
        assertEquals("OK",policy.restore(old,null,0,0));
        assertFalse(RatePolicy.canUseFlags(RatePolicy.NO_MIRIM,RatePolicy.NATIVE));
        assertFalse(RatePolicy.canUseFlags(RatePolicy.NO_MIRIM,RatePolicy.VIDEO));
        assertFalse(RatePolicy.canUseFlags(RatePolicy.NO_MIRIM,RatePolicy.EXTERNAL));
        phone.s[1]=phone.s[3]="null";
        assertNotNull(RatePolicy.reason(phone.s,false,120,0,false));
    }

    private final String[] state={"0","185","185","60","null","0","0","0","null","-1","null"};
    private String check(boolean fixed,int panel){
        return ApplyCheck.problem(state,185,0,false,false,fixed,"0/0",panel,"",null,"",null);
    }
    @Test public void idleIsNotFailureButFixedIsChecked(){
        assertNull(check(false,60));
        assertNull(check(false,0));
        assertNotNull(check(true,60));
        assertNull(check(true,185));
    }
    @Test public void catchDelayedReset(){
        state[2]="120";
        assertNotNull(check(false,185));
        state[2]="185";state[1]="null";state[10]="185";
        assertNotNull(ApplyCheck.problem(state,185,RatePolicy.NATIVE,false,false,false,"1/1",60,"",null,"",null));
        assertNull(ApplyCheck.problem(state,185,RatePolicy.NATIVE,true,false,false,"1/1",60,"",null,"",null));
        assertNotNull(ApplyCheck.problem(state,185,RatePolicy.NATIVE,true,true,false,"1/1",60,"",null,"",null));
    }
    @Test public void flagResetIsReported(){
        assertNotNull(ApplyCheck.problem(state,185,RatePolicy.VIDEO,false,false,false,null,60,"",null,"",null));
        state[8]="1";
        assertNull(ApplyCheck.problem(state,185,RatePolicy.VIDEO,false,false,false,null,60,"",null,"",null));
        assertNotNull(check(false,60));
    }
    @Test public void onlyCheckTablesInUse(){
        assertNull(check(false,120));
        assertNotNull(ApplyCheck.problem(state,185,0,false,false,false,null,120,"2|a.b=120","2|","",null));
        assertNotNull(ApplyCheck.problem(state,185,0,false,false,false,null,120,"2|a.b=120","2|a.b=120","N|a.b=120","null"));
    }
    @Test public void oneWarningOnlyAfterValidSwipeSamples(){
        ApplyCheck check=new ApplyCheck(185);
        for(int n:new int[]{0,60,0,120,90})assertNull(check.swipe(n));
        assertFalse(check.complete());
        assertTrue(check.swipe(90).contains("120 Hz"));
        assertTrue(check.complete());
        assertNull(check.swipe(90));
    }
    @Test public void reachedTargetEndsCheck(){
        ApplyCheck check=new ApplyCheck(144);
        for(int n:new int[]{60,120,144,60,60,60})assertNull(check.swipe(n));
        assertTrue(check.complete());
    }
    @Test public void missingSamplesHaveASeparateWarning(){
        ApplyCheck check=new ApplyCheck(165);
        for(int i=0;i<5;i++)assertNull(check.swipe(0));
        assertTrue(check.swipe(0).contains("读数"));
        assertTrue(check.complete());
    }
}
