package app.songyuan.hertz;

/** Readback after the transaction. A dynamic cap is not a minimum panel rate. */
final class ApplyCheck {
    static String problem(String[] state,int target,int mode,boolean nativeActive,boolean transitions,
                          boolean fixed,String switching,int panel,String apps,String live,String exact,String exactLive){
        if(state==null||state.length!=RatePolicy.KEYS.length)return "设置已提交，但未能重新读取系统设置。";
        String user=mode==RatePolicy.NATIVE?NativeDynamic.user(state):state[1];
        if(RatePolicy.value(user)!=target||RatePolicy.value(state[2])!=target||
                !RatePolicy.idle(state[5]))return "系统已调整用户或峰值上限，未保留 "+target+" Hz。";
        if(mode==RatePolicy.NATIVE&&(!nativeActive||!"null".equals(state[1])))
            return "系统未保留原生动态策略。";
        if((mode==RatePolicy.EXTERNAL?!"1".equals(state[0]):!RatePolicy.idle(state[0]))||
                (mode==RatePolicy.VIDEO?!"1".equals(state[RatePolicy.VIDEO_KEY]):!RatePolicy.idle(state[RatePolicy.VIDEO_KEY])))
            return "外屏或视频状态已变化，未能确认所选方案。";
        if(transitions&&!RatePolicy.pluginAt(state[RatePolicy.PLUGIN_KEY],target))
            return "过渡动画的插件上限已被系统重写。";
        if(fixed&&(!Switching.FIXED.equals(switching)||panel!=target))
            return "未能再次确认固定 "+target+" Hz。"+(panel>0?"当前面板为 "+panel+" Hz。":"无法读取面板。");
        if(!SceneTable.present(apps,live)||!ExactTable.present(exact,exactLive))
            return "未能确认所有应用登记仍然有效。";
        return null;
    }

    // Only sample during actual foreground swipes. Never treat idle 60 Hz as failure.
    final int target;
    private int peak,count,attempts;
    ApplyCheck(int target){this.target=target;}
    boolean complete(){return peak>=target||count>=4||attempts>=6;}
    String swipe(int hz){
        if(complete())return null;
        attempts++;
        if(hz>0){peak=Math.max(peak,hz);count++;}
        if(!complete()||peak>=target)return null;
        if(count<4)return "设置已提交，但未能取得足够的面板读数。请用「监测 15 秒」复测。";
        return "已设置 "+target+" Hz 上限，但本次在跃频内滑动最高只测到 "+peak+
                " Hz。实际档位受系统策略和滑动速度影响，其他应用可能不同。可用「监测 15 秒」复测。";
    }
}
