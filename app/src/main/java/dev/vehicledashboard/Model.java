package dev.vehicledashboard;

final class Model {
    static int displayPreference(int id){return id==2?0:id>0?id:Integer.MAX_VALUE;}
    static final int PROFILE = 6422967;
    static final int PROFILE_LUZ_LOW = 2556358;
    static final int PROFILE_LUZ_KAYAN = 3408311;
    // All three route to Callback_0439_LZ_Kayan / BinderC1516dh in this firmware.
    // Exact allowlist: sharing a protocol-family prefix alone is not sufficient.
    static boolean supportsProfile(Integer profile){return profile!=null&&(profile==PROFILE||profile==PROFILE_LUZ_LOW||profile==PROFILE_LUZ_KAYAN);}
    /** Provisional visual inference: ui5 / 134 toward battery, ui1 / 138 away. */
    static int inferredEnergy(Integer toward,Integer away){
        if(toward==null||away==null||toward<0||toward>1||away<0||away>1)return 0;
        return toward.equals(away)?0:toward==1?1:-1;
    }
    static final class EnergyState {
        final boolean known,toward,away,conflict,engineCharge,regenCharge,engineDrive,batteryDrive;
        final int direction;
        EnergyState(Integer... flags){
            boolean valid=flags.length==6;for(Integer v:flags)valid&=v!=null&&(v==0||v==1);known=valid;
            toward=known&&flags[0]==1;away=known&&flags[4]==1;conflict=toward&&away;
            engineCharge=toward&&flags[2]==1&&!conflict;
            // 134+135+136 is user-observed engine drive + battery charging,
            // not simultaneous engine and wheel regeneration.
            // User-observed regeneration pair: 134 + 139. Keep engine-charge
            // precedence for unverified overlapping sources and reject conflicts.
            regenCharge=toward&&flags[5]==1&&flags[2]==0&&!conflict;
            // User-observed battery -> wheels pair: 135 + 138, not 138 + 139.
            engineDrive=known&&(flags[3]==1||(flags[0]==1&&flags[1]==1&&flags[2]==1));
            batteryDrive=away&&flags[1]==1&&!conflict;
            direction=known?inferredEnergy(flags[0],flags[4]):0;
        }
        String chargingSource(){return !known?"—":conflict?"Mixed / unknown":!toward?"—":engineCharge?"Engine":regenCharge?"Wheels · regen":"Source unknown";}
        String drivingSource(){return !known?"—":engineDrive&&batteryDrive?"Engine + battery":engineDrive?"Engine":batteryDrive?"Battery":"—";}
    }
    static final int TURN_BITS=10003; // Validated LZ 0x35 packet, bits 4 left / 5 right.
    static final int[] CLIMATE_CODES={10,11,12,13,26,62,65,16,18,19,20,49,21,22,23,24,50,25,27,28,37,29,30,31,32,53,98,99,100,101,102,103,104,105,106,107,108,109};
    static final String[] CLIMATE_NAMES={"Power","A/C","Recirculation","Left auto","Right auto","Flag 62","Front defrost","Rear defrost","Left face","Left feet","Left screen","Left flag 49","Left fan","Right face","Right feet","Right screen","Right flag 50","Right fan","Left target temperature","Right target temperature","Temperature unit","Left seat heat","Right seat heat","Left seat ventilation","Right seat ventilation","Flag 53","Left ventilation auto","Right ventilation auto","Left heating auto","Right heating auto","Left heat backrest","Left heat base","Right heat backrest","Right heat base","Left ventilation backrest","Left ventilation base","Right ventilation backrest","Right ventilation base"};
    static boolean isClimateCode(int code){for(int c:CLIMATE_CODES)if(c==code)return true;return false;}
    static boolean boostActive(Integer value){return Integer.valueOf(1).equals(value);}
    static Integer turnBits(int[] packet){
        if(packet==null||packet.length!=15||(packet[0]&255)!=0x2e||(packet[1]&255)!=0x35||(packet[2]&255)!=11)return null;
        int sum=0;for(int i=1;i<packet.length;i++)sum+=packet[i]&255;
        if((sum&255)!=255)return null;
        return (packet[3]>>4)&3;
    }
    static boolean turnActive(Integer bits,boolean left,long ageMs){
        return bits!=null&&bits>=0&&bits<=3&&ageMs>=0&&ageMs<=3000&&(bits&(left?1:2))!=0;
    }
    static final int AMBIENT_TEMP = 10002; // Main module 0 / callback 40, not CAN module 7.
    static String ambientTemperature(Integer encoded){
        if(encoded==null||(encoded&~0x10007fff)!=0)return "—";
        int raw=encoded&0x7fff;if(raw==0||raw==0x7fff)return "—";
        boolean fahrenheit=(encoded&0x10000000)!=0;
        double value=(raw-1000)/10.0;
        if(value<(fahrenheit?-76:-60)||value>(fahrenheit?212:100))return "—";
        return String.format(java.util.Locale.US,"%.1f °%s",value,fahrenheit?"F":"C");
    }
    static final int SPEED = 10001; // App-local key for Main module 0 callback 101, km/h.
    // LZ packet 0x34 / subtype 0: current journey, not a locally reset timer.
    static String tripTime(Integer raw){
        if(raw==null||raw<0||raw>=0xffffff||(raw&255)>59)return "—";
        return String.format(java.util.Locale.US,"%d:%02d",raw>>8,raw&255);
    }
    static String tripDistance(Integer raw){return raw==null||raw<0||raw>=0xffffff?"—":String.valueOf(raw);}
    static String tripTenths(Integer raw){return raw==null||raw<0||raw>=65535?"—":String.format(java.util.Locale.US,"%.1f",raw/10.0);}
    // Firmware reports tenths of L/100 km. Zero has no finite reciprocal.
    static String tripKmPerLiter(Integer raw){return raw==null||raw<=0||raw>=65535?"—":String.format(java.util.Locale.US,"%.1f",1000.0/raw);}
    static String speed(Integer value){return value==null||value<0||value>400?"—":String.valueOf(value);}
    // Firmware's physical wheel order: FL, FR, RL, RR. Front points LEFT in our view.
    static final int[] WHEEL_CODES = {142,143,144,145};
    static final String[] WHEEL_NAMES = {"Front left","Front right","Rear left","Rear right"};
    static boolean hasPressure(Integer raw,Integer unit){
        return raw!=null&&raw>0&&raw<255&&unit!=null&&unit>=0&&unit<=2;
    }
    static String pressure(Integer raw,Integer unit){
        if(!hasPressure(raw,unit))return "—";
        if(unit==0)return String.format(java.util.Locale.US,"%.1f psi",raw/10.0*14.5037738);
        if(unit==1)return raw+" psi";
        if(unit==2)return String.format(java.util.Locale.US,"%.1f psi",raw*10.0*0.145037738);
        return "—";
    }
    static String opening(Integer value){return value==null||value<0||value>1?"Unknown":value==1?"Open":"Closed";}
    static float openingProgress(float current,Integer state,float seconds,float duration){
        if(state==null||state<0||state>1)return 0;
        float target=state==1?1:0,step=Math.max(0,Math.min(.08f,seconds))/duration;
        return current+Math.copySign(Math.min(Math.abs(target-current),step),target-current);
    }
    static int doorCode(int physicalCode,boolean swapRear){return swapRear&&physicalCode==3?4:swapRear&&physicalCode==4?3:physicalCode;}
    static final class Setting {
        final String group, name, note; final int id, feedback, min, max, scale; final String[] choices; final String unit;
        Setting(String g,String n,String note,int id,int feedback,int min,int max,int scale,String unit,String... choices) {
            this.group=g;this.name=n;this.note=note;this.id=id;this.feedback=feedback;this.min=min;this.max=max;this.scale=scale;this.unit=unit;this.choices=choices;
        }
        boolean valid(int v){return v>=min && v<=max;}
        String label(int v){if(!valid(v)) return "Unavailable";return choices.length>0?choices[v-min]:String.valueOf(v*scale)+unit;}
    }
    static final Setting[] SETTINGS = {
        new Setting("LIGHTING","Daytime running lights","",0,115,0,1,1,"","Off","On"),
        new Setting("LIGHTING","Ambient brightness","Brightness only · no color control",3,114,0,10,10,"%"),
        new Setting("LIGHTING","Exterior light delay","Time before exterior lights switch off",1,125,1,12,10," sec"),
        new Setting("LIGHTING","Interior light delay","Time before interior lights switch off",2,113,0,30,10," sec"),
        new Setting("ACCESS & COMFORT","Unlocking","",7,119,0,1,1,"","All doors","Driver door"),
        new Setting("ACCESS & COMFORT","Automatic locking","",8,120,0,2,1,"","Off","After ignition","While driving"),
        new Setting("ACCESS & COMFORT","Comfort entry","Requires compatible vehicle equipment",10,121,0,1,1,"","Off","On"),
        new Setting("ACCESS & COMFORT","Mirror tilt in reverse","",6,118,0,1,1,"","Off","On"),
        new Setting("WIPERS","Rain-sensing wipers","",4,116,0,1,1,"","Automatic","Manual"),
        new Setting("WIPERS","Rear wiper in reverse","",5,117,0,1,1,"","Automatic","Manual"),
        new Setting("CLIMATE","Climate intensity","",17,124,0,2,1,"","Soft","Normal","Strong"),
        new Setting("CLIMATE","Automatic recirculation","",11,123,0,1,1,"","Off","On"),
        new Setting("CLIMATE","Air vent panel","Original firmware option; physical effect unverified",9,122,0,1,1,"","Off","On")
    };
    static boolean canWrite(boolean live,Integer profile,Integer current,Setting s,int value) {
        return live && supportsProfile(profile) && current!=null && s.valid(current) && s.valid(value);
    }
}
