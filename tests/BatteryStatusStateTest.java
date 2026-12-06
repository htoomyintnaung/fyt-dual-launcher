package dev.vehicledashboard;

public final class BatteryStatusStateTest {
    private static int checks;
    private static void expect(BatteryStatusState s,Integer percent,int direction){
        checks++;
        if(!java.util.Objects.equals(s.percent(),percent)||s.direction()!=direction)throw new AssertionError("Battery state "+checks);
    }
    private static void flags(BatteryStatusState s,int... flags){for(int i=0;i<flags.length;i++)s.value(134+i,flags[i]);}
    public static void main(String[] args){
        BatteryStatusState s=new BatteryStatusState();expect(s,null,0);
        s.connected(true);s.value(140,50);expect(s,null,0);
        s.value(1000,Model.PROFILE);expect(s,null,0);s.value(140,50);expect(s,50,0);
        flags(s,1,1,1,0,0,0);expect(s,50,1); // engine charging + driving
        flags(s,1,0,0,0,0,1);expect(s,50,1); // regeneration
        flags(s,0,1,0,0,1,0);expect(s,50,-1);
        flags(s,1,1,0,0,1,0);expect(s,50,0); // conflict
        flags(s,0,0,0,0,0,0);expect(s,50,0);
        s.value(134,2);expect(s,50,0);
        for(int value:new int[]{-1,101,255}){s.value(140,value);expect(s,null,0);}
        s.value(140,0);expect(s,0,0);s.value(140,100);expect(s,100,0);
        s.value(1000,42);expect(s,null,0);s.value(140,60);expect(s,null,0);
        s.value(1000,Model.PROFILE_LUZ_LOW);expect(s,null,0);s.value(140,60);expect(s,60,0);
        s.connected(false);expect(s,null,0);s.connected(true);expect(s,null,0);
        s.value(1000,Model.PROFILE_LUZ_KAYAN);s.value(140,30);flags(s,0,1,0,0,1,0);expect(s,30,-1);
        s.value(1000,Model.PROFILE_LUZ_KAYAN);expect(s,30,-1);
        System.out.println("PASS: "+checks+" status battery checks");
    }
}
