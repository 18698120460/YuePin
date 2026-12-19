package app.songyuan.hertz;

import java.io.IOException;
import java.util.regex.Pattern;

/** MiRIM reads only the secure key. PowerKeeper falls back to the system key. */
final class NativeDynamic {
    private NativeDynamic(){}
    static int flagsFor(int mode){
        return mode==RatePolicy.NATIVE?RatePolicy.DIRECT:mode;
    }
    static boolean validBase(String value){
        return RatePolicy.number(value)||"-1".equals(value);
    }
    static String user(String secure,String fallback){
        return "null".equals(secure)?fallback:secure;
    }
    static String user(String[] state){
        return user(state[1],state[RatePolicy.FALLBACK_KEY]);
    }
    private static boolean line(String dump,String key,int value){
        return Pattern.compile("(?m)^[ \\t]*"+key+":[ \\t]*"+value+"[ \\t]*\\r?$").matcher(dump).find();
    }
    static boolean confirmed(String dump,int user){
        return (user==0||user==60)&&line(dump,"user refresh rate",user)
                &&line(dump,"max refresh rate in policy",60)
                &&line(dump,"current interact refresh rate",0);
    }
    private static void await(RatePolicy.Port port,int user)throws Exception{
        for(int attempt=0;attempt<5;attempt++){
            port.settle();
            if(port.nativePolicy(user))return;
        }
        throw new IOException("MiRIM did not release interaction control");
    }
    static void enter(RatePolicy.Port port,String target)throws Exception{
        if(!RatePolicy.validRate(RatePolicy.value(target))||RatePolicy.value(target)<=120)
            throw new IOException("Invalid dynamic target");
        port.write(RatePolicy.FALLBACK_KEY,target);
        port.write(1,"60");
        await(port,60);
        port.write(1,"null");
        await(port,0);
    }
}
