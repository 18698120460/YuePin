package app.songyuan.hertz;

import java.util.*;
import java.util.regex.*;

/** No firmware version assumptions. A missing mode list is different from an empty intersection. */
final class Compatibility {
    private Compatibility(){}
    private static final Pattern RATE=Pattern.compile("(?i)\\brefresh\\s*rate\\s*[:=]\\s*([0-9]{1,3}(?:\\.[0-9]+)?)\\s*Hz\\b");

    static boolean xiaomi(String manufacturer,String brand){
        for(String s:new String[]{manufacturer,brand})
            if("Xiaomi".equalsIgnoreCase(s)||"Redmi".equalsIgnoreCase(s)||"POCO".equalsIgnoreCase(s))return true;
        return false;
    }
    static int[] parseModes(String output){
        Matcher m=RATE.matcher(output);
        Set<Integer> found=new HashSet<>();
        while(m.find())found.add(Math.round(Float.parseFloat(m.group(1))));
        return found.isEmpty()?null:Arrays.stream(RatePolicy.RATES).filter(found::contains).toArray();
    }
    static int[] modes(float... raw){
        if(raw.length==0)return null;
        return Arrays.stream(RatePolicy.RATES).filter(hz->{
            for(float n:raw)if(Math.round(n)==hz)return true;
            return false;
        }).toArray();
    }
    static boolean has(int[] rates,int hz){
        return rates!=null&&Arrays.binarySearch(rates,hz)>=0;
    }
    static String label(int[] rates){
        if(rates==null)return "未读到";
        if(rates.length==0)return "无匹配档位";
        StringJoiner text=new StringJoiner(" / ",""," Hz");
        for(int hz:rates)text.add(""+hz);
        return text.toString();
    }
    static String problem(int[] rates,int hz,int mode,String scenes){
        if(rates==null)return "无法读取内屏档位，请检查 Shizuku 后重试";
        if(!has(rates,hz))return "内屏未开放 "+hz+" Hz。可用档位为 "+label(rates);
        if(RatePolicy.effective(hz,mode)==RatePolicy.NATIVE&&!has(rates,60))
            return "原生动态需要 60 Hz 过渡档，请换用其他方案";
        for(int rate:SceneTable.entries(scenes).values())if(!has(rates,rate))
            return "内屏未开放应用名单中的 "+rate+" Hz，请在「管理应用」里调整";
        return null;
    }
}
