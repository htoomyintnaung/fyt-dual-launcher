package dev.vehicledashboard;

/** 970 Panamera S E-Hybrid dimensions projected onto our stylized illustration.
 * Sources, bounds and limitations are documented in GEOMETRY.txt. */
final class VehicleGeometry {
    static final float LENGTH_MM=5015,WIDTH_MM=1931,WHEELBASE_MM=2920,REAR_OVERHANG_MM=1115;
    static final float FRONT_OVERHANG_MM=LENGTH_MM-WHEELBASE_MM-REAR_OVERHANG_MM;
    static final float FRONT_TRACK_MM=1658,REAR_TRACK_MM=1662;
    static final float BITMAP_SCALE=720f/1774;
    static final float NOSE_X=210+41*BITMAP_SCALE,TAIL_X=210+1718*BITMAP_SCALE;
    static final float BODY_TOP=40+140*BITMAP_SCALE,BODY_BOTTOM=40+737*BITMAP_SCALE;
    // Roof / rear-glass visual spine at bitmap y=430 (body bounds include asymmetric trim).
    static final float ENERGY_CENTER_Y=40+430*BITMAP_SCALE;
    static final float CENTER_Y=(BODY_TOP+BODY_BOTTOM)/2;
    static final float LENGTH_SCALE=(TAIL_X-NOSE_X)/LENGTH_MM;
    static final float WIDTH_SCALE=(BODY_BOTTOM-BODY_TOP)/WIDTH_MM;
    static final float FRONT_AXLE=NOSE_X+FRONT_OVERHANG_MM*LENGTH_SCALE;
    static final float REAR_AXLE=FRONT_AXLE+WHEELBASE_MM*LENGTH_SCALE;
    static final float FRONT_TOP=CENTER_Y-FRONT_TRACK_MM*WIDTH_SCALE/2;
    static final float FRONT_BOTTOM=CENTER_Y+FRONT_TRACK_MM*WIDTH_SCALE/2;
    static final float REAR_TOP=CENTER_Y-REAR_TRACK_MM*WIDTH_SCALE/2;
    static final float REAR_BOTTOM=CENTER_Y+REAR_TRACK_MM*WIDTH_SCALE/2;
    // Display markers sit at the body edges, separate from true track centers.
    static final float MARKER_TOP=BODY_TOP+2,MARKER_BOTTOM=BODY_BOTTOM-2;
    static final float FRONT_CONTROL_X=245,LIGHTS_Y=BODY_TOP-36;
    static final float HOOD_Y=2*CENTER_Y-LIGHTS_Y;
    // Schematic BMS placement is separate from the measured wheel geometry.
    static final float BMS_X=REAR_AXLE-80;
    private VehicleGeometry(){}
}
