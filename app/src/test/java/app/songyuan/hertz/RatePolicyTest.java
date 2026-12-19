package app.songyuan.hertz;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class RatePolicyTest {
    final String[] base={"0","120","120","60","null","0","0","0"};
    final String[] initial=Arrays.copyOf(base,9);
    {initial[8]="null";}
    final String[] fresh=Arrays.copyOf(initial,11);
    {fresh[9]="-1";fresh[10]="null";}
    final Fake port=new Fake();
    final RatePolicy policy=new RatePolicy(port);
    class Fake implements RatePolicy.Port {
        String[] s=fresh.clone();
        int writes,fail=-1,videoWrites,pluginWrites;
        boolean scene60,overwrite,permanentFailure,ignore,unsupported;
        String raw="null",type="1";
        boolean wrongPanel,ignoreSwitch;
        int switchWrites,failSwitch=-1;
        int maxPolicy=120,lowWrites=0;
        boolean blockRelease=false;
        public boolean nativePolicy(int user){
            return maxPolicy==60&&(user==0?"null".equals(s[1])&&!blockRelease:"60".equals(s[1]));
        }
        public String switching(){return raw+"/"+type;}
        public void writeSwitch(String value)throws Exception{
            if(++switchWrites==failSwitch)throw new Exception();
            if(ignoreSwitch)return;
            raw=value;
            if(!"null".equals(value))type=value;
        }
        public String displayModes(){
            String rate=NativeDynamic.user(s)+".00 Hz";
            return " activeMode={id=2, vsyncRate="+(wrongPanel?"60.00 Hz":rate)+"}\n"+
                " displayManagerPolicy={defaultModeId=1, primaryRanges={physical=["+rate+", "+rate+"]}}";
        }
        public String[] read(){return s.clone();}
        public void write(int key,String value) throws Exception {
            assertTrue(key<4||key==8||key==9||key==10);
            if(key==8) videoWrites++;
            if(key==9)pluginWrites++;
            if(++writes==fail||permanentFailure)throw new Exception("denied");
            if(!ignore)s[key]=value;
            if(!ignore&&key==1&&!"null".equals(value)){
                maxPolicy=Math.min(120,RatePolicy.value(value));
                if("60".equals(value))lowWrites++;
            }
        }
        public boolean supported(int hz){return !unsupported;}
        public int mirim(){return ("1".equals(s[0])?2:0)|("1".equals(s[8])?1:0);}
        public String plugin(){return s[9];}
        public void settle(){
            if(scene60)s[3]="60";
            if(overwrite&&"185".equals(s[9]))s[9]="120";
        }
    }
    @Test public void changeAndRestore(){
        for(int hz:new int[]{185,165,144,120,90,60,185}){
            assertEquals("OK",policy.apply(hz,base,true,2,false,false,null,0));
            assertEquals(hz>120?"1":"0",port.s[0]);
            for(int k=1;k<4;k++) assertEquals(""+hz,port.s[k]);
        }
        assertEquals("OK",policy.restore(base,null,0,0));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void rejectBadRequests(){
        for(int n:new int[]{-1,0,59,145,184,200})assertTrue(policy.apply(n,base,false,2,false,false,null,0).startsWith("STOP"));
        for(int ix:new int[]{0,4,5,6,7}){
            port.s=fresh.clone();port.s[ix]="120";
            assertTrue(policy.apply(185,base,false,2,false,false,null,0).startsWith("STOP"));
        }
        assertEquals(0,port.writes);
    }
    @Test public void refuseMalformedBackup(){
        String[] a=initial.clone();a[2]="185 && bogus";
        assertNotEquals("OK",policy.restore(a,null,0,0));
        assertNotEquals("OK",policy.restore(null,null,0,0));
        assertEquals(0,port.writes);
    }
    @Test public void restoreAfterFailureOnEachStep(){
        for(int n=1;n<=4;n++){
            port.writes=0;port.fail=n;
            assertTrue(policy.apply(185,base,false,2,false,false,null,0).startsWith("BACK"));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void failureWhileChangingPreservesPreviousRate(){
        assertEquals("OK",policy.apply(185,base,false,2,false,false,null,0));
        String[] prev=port.read();port.fail=port.writes+2;
        assertTrue(policy.apply(144,base,true,2,false,false,null,0).startsWith("BACK"));
        assertArrayEquals(prev,port.s);
        assertEquals("OK",policy.restore(base,null,0,0));
    }
    @Test public void detectPermissionLoss(){
        port.permanentFailure=true;
        assertTrue(policy.apply(185,base,false,2,false,false,null,0).startsWith("KEEP"));
        assertNotEquals("OK",policy.restore(base,null,0,0));
    }
    @Test public void unsupportedOrIgnored(){
        port.unsupported=true;
        assertTrue(policy.apply(185,base,false,2,false,false,null,0).startsWith("STOP"));
        port.unsupported=false;port.ignore=true;
        assertTrue(policy.apply(185,base,false,2,false,false,null,0).startsWith("BACK"));
    }
    @Test public void panelDoesNotUseDesiredModes(){
        assertEquals(60,RatePolicy.panel("   activeMode={id=5, resolution=1200x2608, vsyncRate=60.00 Hz, group=0}\n mode=185.00 Hz"));
        assertEquals(185,RatePolicy.panel("activeMode={id=1, vsyncRate=185.00 Hz}"));
        assertEquals(0,RatePolicy.panel("supportedModes=[185.00 Hz]"));
    }
    @Test public void migrateAndSwitchAllModes(){
        assertEquals(8,base.length);
        assertEquals("OK",policy.apply(185,base,false,2,false,false,null,0));
        assertEquals(0,port.videoWrites);
        String[] video=RatePolicy.baseline(base,"null");
        assertEquals("OK",policy.apply(185,video,true,1,false,false,null,0));
        assertEquals("0",port.s[0]);assertEquals("1",port.s[8]);
        assertTrue(RatePolicy.matches(port.s,185,1,false));
        assertEquals("OK",policy.apply(185,video,true,0,true,false,null,0));
        assertEquals("null",port.s[8]);
        assertTrue(RatePolicy.matches(port.s,185,0,false));
        assertEquals("OK",policy.restore(base,null,0,0));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void directDoesNotWriteFlags(){
        assertEquals("OK",policy.apply(185,base,false,0,false,false,null,0));
        assertEquals(3,port.writes);
        assertEquals(0,port.videoWrites);
        assertEquals("OK",policy.restore(base,null,0,0));
        assertEquals(0,port.videoWrites);
    }
    @Test public void videoRestoreNullAndZero(){
        for(String old:new String[]{"null","0"}){
            port.s[8]=old;
            String[] video=RatePolicy.baseline(base,old);
            assertEquals("OK",policy.apply(185,video,false,1,false,false,null,0));
            assertEquals("OK",policy.apply(165,video,true,1,true,false,null,0));
            assertEquals("OK",policy.restore(video,null,0,0));
            assertEquals(old,port.s[8]);assertEquals("0",port.s[0]);
            assertArrayEquals(base,Arrays.copyOf(port.s,8));
        }
    }
    @Test public void dropToLowAndSwitchToExternal(){
        for(int hz:new int[]{120,90,60,185}){
            String[] video=RatePolicy.baseline(base,"null");
            assertEquals("OK",policy.apply(185,video,false,1,false,false,null,0));
            assertEquals("OK",policy.apply(hz,video,true,2,true,false,null,0));
            assertEquals("null",port.s[8]);
            assertEquals(hz>120?"1":"0",port.s[0]);
            assertEquals("OK",policy.restore(base,null,0,0));
        }
    }
    @Test public void unknownVideoStateIsNeverTakenOver(){
        port.s[8]="1";
        assertTrue(policy.apply(185,initial,true,1,false,false,null,0).startsWith("STOP"));
        assertTrue(policy.apply(185,base,false,0,false,false,null,0).startsWith("STOP"));
        assertTrue(policy.apply(185,base,false,1,false,false,null,0).startsWith("STOP"));
        assertTrue(policy.apply(185,base,false,7,false,false,null,0).startsWith("STOP"));
        assertNull(RatePolicy.baseline(base,"1"));
        assertEquals(0,port.writes);
        assertEquals("OK",policy.restore(base,null,0,0));
        assertEquals("1",port.s[8]);assertEquals(0,port.videoWrites);
    }
    @Test public void failDuringVideoOrFlagSwap(){
        for(int n=1;n<=4;n++){
            port.writes=0;port.fail=n;
            assertTrue(policy.apply(185,initial,false,1,false,false,null,0).startsWith("BACK"));
            assertArrayEquals(fresh,port.s);
        }
        port.fail=-1;
        assertEquals("OK",policy.apply(185,initial,false,1,false,false,null,0));
        String[] active=port.read();
        port.fail=port.writes+2;
        assertTrue(policy.apply(185,initial,true,2,true,false,null,0).startsWith("BACK"));
        assertArrayEquals(active,port.s);
        assertEquals("OK",policy.restore(initial,null,0,0));
    }
    @Test public void independentSwitchAcrossAllModes(){
        for(int mode=0;mode<=2;mode++){
            String[] original=mode==1?initial:base;
            assertEquals("OK",policy.apply(185,original,false,mode,false,true,"-1",0));
            assertTrue(RatePolicy.matches(port.s,185,mode,true));
            assertEquals("OK",policy.apply(165,original,true,mode,mode==1,true,"-1",185));
            assertEquals("165",port.plugin());
            assertEquals("OK",policy.apply(165,original,true,mode,mode==1,false,"-1",165));
            assertEquals("-1",port.plugin());
            assertTrue(RatePolicy.matches(port.s,165,mode,false));
            assertEquals("OK",policy.restore(original,null,0,0));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void switchModesWhileLeavingPluginOn(){
        assertEquals("OK",policy.apply(185,base,false,0,false,true,"-1",0));
        assertEquals("OK",policy.apply(185,initial,true,1,false,true,"-1",185));
        assertEquals("1",port.s[8]);
        assertEquals("OK",policy.apply(185,initial,true,2,true,true,"-1",185));
        assertEquals("null",port.s[8]);assertEquals("1",port.s[0]);
        assertEquals("OK",policy.apply(90,base,true,2,false,true,"-1",185));
        assertEquals("90",port.plugin());assertEquals("0",port.s[0]);
        assertEquals("OK",policy.apply(60,base,true,2,false,false,"-1",90));
        assertEquals("-1",port.plugin());
        assertEquals("OK",policy.restore(base,null,0,0));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void restoreAllPluginBaselines(){
        for(String old:new String[]{"-1","0","null"}){
            port.s[9]=old;
            assertEquals("OK",policy.apply(185,initial,false,1,false,true,old,0));
            assertEquals("OK",policy.restore(initial,old,185,0));
            assertEquals(old,port.plugin());assertEquals("null",port.s[8]);
            assertArrayEquals(base,Arrays.copyOf(port.s,8));
        }
    }
    @Test public void powerKeeperLowerVoteAllowedOnlyWithPlugin(){
        port.scene60=true;
        assertEquals("OK",policy.apply(185,base,false,0,false,true,"-1",0));
        assertTrue(RatePolicy.matches(port.s,185,0,true));
        assertFalse(RatePolicy.matches(port.s,185,0,false));
        port.s[9]="-1";
        assertFalse(RatePolicy.matches(port.s,185,0,true));
        assertEquals("OK",policy.apply(185,base,true,0,false,true,"-1",185));
        assertEquals(185,RatePolicy.value(port.plugin()));
    }
    @Test public void avoidForeignPlugin(){
        port.s[9]="120";
        assertTrue(policy.apply(185,base,false,0,false,true,"-1",0).startsWith("STOP"));
        assertNotEquals("OK",policy.restore(base,"-1",185,0));
        assertEquals(0,port.writes);
        assertEquals("OK",policy.apply(185,base,false,0,false,false,null,0));
        assertEquals("OK",policy.restore(base,null,0,0));
        assertEquals("120",port.plugin());assertEquals(0,port.pluginWrites);
    }
    @Test public void neverOverwriteReplacedPluginOnRollback(){
        port.overwrite=true;
        assertTrue(policy.apply(185,initial,false,1,false,true,"-1",0).startsWith("KEEP"));
        assertEquals("120",port.plugin());
        assertEquals(1,port.pluginWrites);
        port.s[9]="-1";
        assertEquals("OK",policy.restore(initial,"-1",0,185));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void recoverInterruptedPluginSwitch(){
        for(String at:new String[]{"165","185","-1"}){
            port.s[9]=at;
            assertEquals("OK",policy.restore(base,"-1",165,185));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void malformedPluginBackupsRejected(){
        for(String old:new String[]{null,"-2","185",";","-1.0"}){
            assertTrue(policy.apply(185,base,false,0,false,true,old,0).startsWith("STOP"));
        }
        assertNotEquals("OK",policy.restore(base,"185",185,0));
        assertTrue(policy.apply(60,base,false,0,false,true,"-1",0).startsWith("STOP"));
        assertFalse(RatePolicy.number("-1"));
        assertEquals(0,port.writes);
    }
    @Test public void pluginFailureRollsBack(){
        for(int i=1;i<=5;i++){
            port.writes=0;port.fail=i;
            assertTrue(policy.apply(185,initial,false,1,false,true,"-1",0).startsWith("BACK"));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void readBothFlags()throws Exception{
        assertEquals(1,RatePolicy.flags("  externalDisplayConnected: false\n  frameInsertingForVideo: true\n"));
        assertEquals(2,RatePolicy.flags("externalDisplayConnected: true\nframeInsertingForVideo: false"));
        try{RatePolicy.flags("externalDisplayConnected: false");fail();}catch(java.io.IOException expected){}
    }
    @Test public void fixedCombinesWithEveryModeAndRestoresIndependently(){
        for(int mode=0;mode<=2;mode++){
            String[] original=mode==1?initial:base;
            assertEquals("OK",policy.apply(185,original,false,mode,false,false,null,0,true,"null/1",false));
            assertEquals("0/0",port.switching());
            assertTrue(RatePolicy.matches(port.s,185,mode,false));
            assertEquals("OK",policy.apply(165,original,true,mode,mode==1,false,null,0,true,"null/1",true));
            assertEquals("0/0",port.switching());
            assertEquals("OK",policy.apply(165,original,true,mode,mode==1,false,null,0,false,"null/1",true));
            assertEquals("null/1",port.switching());
            assertTrue(RatePolicy.matches(port.s,165,mode,false));
            assertEquals("OK",policy.restore(original,null,0,0));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void keepLockWhenChangingModesAndCaps(){
        assertEquals("OK",policy.apply(185,base,false,0,false,false,null,0,true,"null/1",false));
        assertEquals("OK",policy.apply(185,initial,true,1,false,false,null,0,true,"null/1",true));
        assertEquals("OK",policy.apply(185,initial,true,2,true,false,null,0,true,"null/1",true));
        for(int hz:RatePolicy.RATES){
            assertEquals("OK",policy.apply(hz,base,true,2,false,false,null,0,true,"null/1",true));
            assertEquals("0/0",port.switching());
        }
        assertEquals("OK",policy.restore(base,null,0,0,"null/1"));
        assertEquals("null/1",port.switching());
        assertArrayEquals(fresh,port.s);
    }
    @Test public void originalSwitchTypeSurvivesRestore(){
        for(String raw:new String[]{"null","0","1","2","3"}){
            port.raw=raw;port.type=raw.equals("null")?"2":raw;
            String before=port.switching();
            assertEquals("OK",policy.apply(185,base,false,0,false,false,null,0,true,before,false));
            assertEquals("OK",policy.restore(base,null,0,0,before));
            assertEquals(before,port.switching());
        }
    }
    @Test public void dynamicAndLegacyRestoreNeverTouchSwitch(){
        assertEquals("OK",policy.apply(185,base,false,0,false,false,null,0));
        assertEquals("OK",policy.restore(base,null,0,0));
        assertEquals(0,port.switchWrites);
    }
    @Test public void rejectUnknownOrStaleBackup(){
        for(String state:new String[]{null,"-1/1","0/1","1/0","null/4","null/2","1/1","bad"}){
            assertTrue(policy.apply(185,base,false,0,false,false,null,0,true,state,false).startsWith("STOP:"));
        }
        assertNotEquals("OK",policy.restore(base,null,0,0,"0/3"));
        assertEquals(0,port.writes+port.switchWrites);
    }
    @Test public void failedLockRollsBackVideoAndMode(){
        port.wrongPanel=true;
        assertTrue(policy.apply(185,initial,false,1,false,false,null,0,true,"null/1",false).startsWith("BACK:"));
        assertArrayEquals(fresh,port.s);
        assertEquals("null/1",port.switching());
        port.wrongPanel=false;port.ignoreSwitch=true;
        assertTrue(policy.apply(185,base,false,2,false,false,null,0,true,"null/1",false).startsWith("BACK:"));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void restoreAfterInterruptedDeletion(){
        port.raw="0";port.type="0";port.failSwitch=2;
        assertNotEquals("OK",policy.restore(base,null,0,0,"null/1"));
        assertEquals("1/1",port.switching());
        assertEquals("OK",policy.restore(base,null,0,0,"null/1"));
        assertEquals("null/1",port.switching());
    }
    @Test public void unlockFailureKeepsPriorLock(){
        assertEquals("OK",policy.apply(185,base,false,2,false,false,null,0,true,"null/1",false));
        port.failSwitch=port.switchWrites+2;
        assertTrue(policy.apply(120,base,true,0,false,false,null,0,false,"null/1",true).startsWith("BACK:"));
        assertEquals("0/0",port.switching());
        assertTrue(RatePolicy.matches(port.s,185,2,false));
    }
    @Test public void parseDirectorAndConfirmedPhysicalRange()throws Exception{
        assertEquals("null/1",Switching.snapshot("null","  mModeSwitchingType: SWITCHING_TYPE_WITHIN_GROUPS\n"));
        assertEquals("0/0",Switching.snapshot("0","  mModeSwitchingType: SWITCHING_TYPE_NONE"));
        try{Switching.snapshot("null","unknown");fail();}catch(java.io.IOException expected){}
        assertTrue(Switching.atTarget(port.displayModes(),120));
        assertFalse(Switching.atTarget(port.displayModes().replace("[120.00","[0.00"),120));
        assertFalse(Switching.atTarget(port.displayModes().replace("[120.00","[inf"),120));
        assertFalse(Switching.atTarget(port.displayModes(),185));
    }
    private String dynamic(int hz,boolean managed,boolean own,String backup,boolean fixed,boolean ownSwitch){
        return policy.apply(hz,base,managed,RatePolicy.NATIVE,false,false,null,0,
                fixed,(fixed||ownSwitch)?"null/1":null,ownSwitch,backup,own);
    }
    @Test public void nativePreservesAndRestoresFallback(){
        for(String old:new String[]{"null","-1","0","90","185"}){
            port.s[10]=old;
            assertEquals("OK",dynamic(185,false,false,old,false,false));
            assertEquals("null",port.s[1]);
            assertEquals("185",NativeDynamic.user(port.s));
            assertEquals(60,port.maxPolicy);
            assertTrue(RatePolicy.matches(port.s,185,3,false));
            assertFalse(RatePolicy.matches(port.s,185,0,false));
            assertEquals("OK",dynamic(144,true,true,old,false,false));
            assertEquals("144",port.s[10]);
            assertEquals("OK",policy.restore(base,null,0,0,null,old));
            assertEquals(old,port.s[10]);
            assertArrayEquals(base,Arrays.copyOf(port.s,8));
        }
        assertEquals(0,port.videoWrites+port.pluginWrites+port.switchWrites);
    }
    @Test public void nativeAllSwitchCombinations(){
        for(boolean fixed:new boolean[]{false,true})for(boolean unlock:new boolean[]{false,true}){
            SceneTableTest scenes=new SceneTableTest();
            String next=unlock?scenes.two:"";
            assertEquals("OK",scenes.table.change("",next,185,()->dynamic(185,false,false,"null",fixed,false)));
            assertEquals(unlock?2:0,scenes.live.size());
            assertEquals(fixed?"0/0":"null/1",port.switching());
            int n=port.lowWrites;
            assertEquals("OK",scenes.table.change(next,next,185,()->dynamic(185,true,true,"null",!fixed,fixed)));
            assertEquals(n,port.lowWrites);
            assertEquals(!fixed?"0/0":"null/1",port.switching());
            assertEquals(unlock?2:0,scenes.live.size());
            assertEquals("OK",policy.restore(base,null,0,0,!fixed?"null/1":null,"null"));
            assertEquals("OK",scenes.table.clear(next,""));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void nativeToOtherModesAndBack(){
        for(int mode=0;mode<3;mode++){
            String[] old=mode==1?initial:base;
            assertEquals("OK",policy.apply(185,old,false,mode,false,false,null,0));
            assertEquals("OK",policy.apply(185,old,true,3,mode==1,false,null,0,false,null,false,"null",false));
            assertEquals(0,port.mirim());
            assertEquals("OK",policy.apply(185,old,true,mode,false,false,null,0,false,null,false,"null",true));
            assertEquals("null",port.s[10]);
            assertTrue(RatePolicy.matches(port.s,185,mode,false));
            assertEquals(120,port.maxPolicy);
            assertEquals("OK",policy.restore(old,null,0,0));
            assertArrayEquals(fresh,port.s);
        }
    }
    @Test public void lowerCapsReleaseFallback(){
        for(int hz:new int[]{60,90,120}){
            port.s[10]="90";
            assertEquals("OK",dynamic(165,false,false,"90",false,false));
            assertEquals("OK",dynamic(hz,true,true,"90",false,false));
            assertEquals("90",port.s[10]);assertEquals(""+hz,port.s[1]);
            assertEquals("OK",policy.restore(base,null,0,0));
        }
    }
    @Test public void nativeFailsAtEachWrite(){
        for(int i=1;i<=5;i++){
            port.fail=i;port.writes=0;
            assertTrue(dynamic(185,false,false,"null",false,false).startsWith("BACK:"));
            assertArrayEquals(fresh,port.s);
            assertEquals(120,port.maxPolicy);
        }
    }
    @Test public void rejectedPolicyRevertsTable(){
        SceneTableTest scenes=new SceneTableTest();
        port.blockRelease=true;
        assertTrue(scenes.table.change("",scenes.two,185,()->dynamic(185,false,false,"null",true,false)).startsWith("BACK:"));
        assertTrue(scenes.live.isEmpty());assertArrayEquals(fresh,port.s);
        assertEquals("null/1",port.switching());
    }
    @Test public void failureLeavingNativeReentersPolicy(){
        assertEquals("OK",dynamic(185,false,false,"null",false,false));
        port.fail=port.writes+3;
        assertTrue(policy.apply(165,base,true,0,false,false,null,0,false,null,false,"null",true).startsWith("BACK:"));
        assertTrue(port.nativePolicy(0));assertTrue(RatePolicy.matches(port.s,185,3,false));
    }
    @Test public void rejectInvalidNativeBaseAndRecoverInterruption(){
        for(String backup:new String[]{null,"null/0","-9","120","invalid"}){
            assertTrue(dynamic(185,false,false,backup,false,false).startsWith("STOP:"));
        }
        assertEquals(0,port.writes);
        port.s[10]="185";port.s[1]="60";
        assertEquals("OK",policy.restore(base,null,0,0,null,"null"));
        assertArrayEquals(fresh,port.s);
    }
    @Test public void parseNativeStatus(){
        String log="  user refresh rate: 0\nmax refresh rate in policy: 60\ncurrent interact refresh rate: 0\n";
        assertTrue(NativeDynamic.confirmed(log,0));
        assertFalse(NativeDynamic.confirmed(log,60));
        assertFalse(NativeDynamic.confirmed(log.replace("60","120"),0));
        assertFalse(NativeDynamic.confirmed(log.replace("rate: 0","rate: 120"),0));
        assertFalse(NativeDynamic.confirmed("[Config] maxRate=60 userRate=0",0));
    }
}
