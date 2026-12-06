package dev.vehicledashboard;
public final class BatteryAnimationTest {
    private static int checks;
    private static void check(boolean ok){checks++;if(!ok)throw new AssertionError("Check "+checks);}
    public static void main(String[] args){
        BatteryAnimation b=new BatteryAnimation();check(Float.isNaN(b.value(0)));
        b.set(20,0);check(b.value(0)==20&&!b.settling(0));
        b.set(80,1000);check(b.value(1000)==20);check(b.value(1325)==50);check(b.value(1650)==80&&!b.settling(1650));
        b.set(10,2000);check(b.value(2325)==45);check(b.value(2650)==10);
        b.set(null,3000);check(Float.isNaN(b.value(3000))&&!b.settling(3000));
        b.set(40,4000);check(b.value(4000)==40);b.set(101,5000);check(Float.isNaN(b.value(5000)));
        check(BatteryAnimation.phase(100,1)>BatteryAnimation.phase(200,1));
        check(BatteryAnimation.phase(100,-1)<BatteryAnimation.phase(200,-1));
        System.out.println("BatteryAnimationTest: "+checks+" checks passed");
    }
}
