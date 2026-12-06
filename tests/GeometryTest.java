package dev.vehicledashboard;
public final class GeometryTest {
    private static int count;
    private static void near(float a,float b){if(Math.abs(a-b)>.01f)throw new AssertionError(a+" != "+b);count++;}
    private static void check(boolean ok){if(!ok)throw new AssertionError("Geometry constraint");count++;}
    public static void main(String[] args){
        near(VehicleGeometry.FRONT_OVERHANG_MM,980);
        near(VehicleGeometry.ENERGY_CENTER_Y,40+430*720f/1774);
        check(VehicleGeometry.ENERGY_CENTER_Y>VehicleGeometry.BODY_TOP&&VehicleGeometry.ENERGY_CENTER_Y<VehicleGeometry.BODY_BOTTOM);
        near(VehicleGeometry.FRONT_AXLE-VehicleGeometry.NOSE_X,980*VehicleGeometry.LENGTH_SCALE);
        near(VehicleGeometry.REAR_AXLE-VehicleGeometry.FRONT_AXLE,2920*VehicleGeometry.LENGTH_SCALE);
        near(VehicleGeometry.TAIL_X-VehicleGeometry.REAR_AXLE,1115*VehicleGeometry.LENGTH_SCALE);
        near((VehicleGeometry.FRONT_AXLE-VehicleGeometry.NOSE_X)/(VehicleGeometry.TAIL_X-VehicleGeometry.NOSE_X),980f/5015);
        near((VehicleGeometry.REAR_AXLE-VehicleGeometry.NOSE_X)/(VehicleGeometry.TAIL_X-VehicleGeometry.NOSE_X),3900f/5015);
        near(VehicleGeometry.FRONT_BOTTOM-VehicleGeometry.FRONT_TOP,1658*VehicleGeometry.WIDTH_SCALE);
        near(VehicleGeometry.REAR_BOTTOM-VehicleGeometry.REAR_TOP,1662*VehicleGeometry.WIDTH_SCALE);
        near((VehicleGeometry.FRONT_TOP+VehicleGeometry.FRONT_BOTTOM)/2,VehicleGeometry.CENTER_Y);
        near((VehicleGeometry.REAR_TOP+VehicleGeometry.REAR_BOTTOM)/2,VehicleGeometry.CENTER_Y);
        check(VehicleGeometry.FRONT_TOP>VehicleGeometry.BODY_TOP&&VehicleGeometry.FRONT_BOTTOM<VehicleGeometry.BODY_BOTTOM);
        check(VehicleGeometry.REAR_TOP>VehicleGeometry.BODY_TOP&&VehicleGeometry.REAR_BOTTOM<VehicleGeometry.BODY_BOTTOM);
        check(VehicleGeometry.NOSE_X<VehicleGeometry.FRONT_AXLE&&VehicleGeometry.FRONT_AXLE<VehicleGeometry.REAR_AXLE&&VehicleGeometry.REAR_AXLE<VehicleGeometry.TAIL_X);
        check(VehicleGeometry.BMS_X+28<742); // Preserve the hatch-glass battery.
        near(VehicleGeometry.BODY_TOP-VehicleGeometry.LIGHTS_Y,VehicleGeometry.HOOD_Y-VehicleGeometry.BODY_BOTTOM);
        near((VehicleGeometry.LIGHTS_Y+VehicleGeometry.HOOD_Y)/2,VehicleGeometry.CENTER_Y);
        near(VehicleGeometry.MARKER_TOP-VehicleGeometry.BODY_TOP,VehicleGeometry.BODY_BOTTOM-VehicleGeometry.MARKER_BOTTOM);
        check(VehicleGeometry.MARKER_TOP<VehicleGeometry.FRONT_TOP&&VehicleGeometry.MARKER_TOP<VehicleGeometry.REAR_TOP);
        check(VehicleGeometry.MARKER_BOTTOM>VehicleGeometry.FRONT_BOTTOM&&VehicleGeometry.MARKER_BOTTOM>VehicleGeometry.REAR_BOTTOM);
        System.out.println("Passed "+count+" geometry checks");
        System.out.printf(java.util.Locale.US,"Axles: front %.3f, rear %.3f; track centers: front %.3f/%.3f, rear %.3f/%.3f%n",VehicleGeometry.FRONT_AXLE,VehicleGeometry.REAR_AXLE,VehicleGeometry.FRONT_TOP,VehicleGeometry.FRONT_BOTTOM,VehicleGeometry.REAR_TOP,VehicleGeometry.REAR_BOTTOM);
    }
}
