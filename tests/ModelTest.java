package dev.vehicledashboard;
public final class ModelTest {
 public static void main(String[] args){int count=0;java.util.Set<Integer> ids=new java.util.HashSet<>();
  if(Model.displayPreference(2)>=Model.displayPreference(1)||Model.displayPreference(1)>=Model.displayPreference(3)||Model.displayPreference(0)!=Integer.MAX_VALUE)throw new AssertionError("Secondary display preference");count+=3;
  Integer[] profiles={null,0,-1,6422967,2556358,2556359,3408311,1900998,3408310,3408312,3408331};
  for(Integer profile:profiles){boolean expected=Integer.valueOf(6422967).equals(profile)||Integer.valueOf(2556358).equals(profile)||Integer.valueOf(3408311).equals(profile);if(Model.supportsProfile(profile)!=expected)throw new AssertionError("Profile allowlist");count++;}
  for(Model.Setting s:Model.SETTINGS){if(!ids.add(s.id))throw new AssertionError("Duplicate command");
   for(int v=s.min;v<=s.max;v++){if(!s.valid(v)||s.label(v).equals("Unavailable"))throw new AssertionError();count++;}
   if(Model.canWrite(false,Model.PROFILE,s.min,s,s.min)||Model.canWrite(false,Model.PROFILE,s.min,s,s.min)||Model.canWrite(true,1,s.min,s,s.min)||Model.canWrite(true,Model.PROFILE,null,s,s.min)||Model.canWrite(true,Model.PROFILE,s.min,s,s.max+1))throw new AssertionError("Write gate");
   if(!Model.canWrite(true,Model.PROFILE,s.min,s,s.max))throw new AssertionError("Valid write");count+=6;
   for(int low:new int[]{Model.PROFILE_LUZ_LOW,Model.PROFILE_LUZ_KAYAN}){
   if(!Model.canWrite(true,low,s.min,s,s.max)||Model.canWrite(false,low,s.min,s,s.min)||Model.canWrite(false,low,s.min,s,s.min)||Model.canWrite(true,null,s.min,s,s.min)||Model.canWrite(true,low,null,s,s.min)||Model.canWrite(true,low,s.min-1,s,s.min)||Model.canWrite(true,low,s.min,s,s.max+1))throw new AssertionError("Low profile write gate");count+=7;
   }
  }
  Object[][] pressures={{24,0,"34.8 psi"},{35,1,"35 psi"},{24,2,"34.8 psi"},{25,0,"36.3 psi"},{27,0,"39.2 psi"},{25,2,"36.3 psi"},{27,2,"39.2 psi"},{0,0,"—"},{255,0,"—"},{-1,1,"—"},{256,2,"—"},{null,0,"—"},{24,null,"—"},{24,3,"—"}};
  for(Object[] row:pressures){if(!Model.pressure((Integer)row[0],(Integer)row[1]).equals(row[2]))throw new AssertionError("Pressure conversion");count++;}
  // Use the same availability gate for rendering and formatting, independently per wheel.
  for(Integer raw:new Integer[]{null,-1,0,1,24,254,255,256})for(Integer unit:new Integer[]{null,-1,0,1,2,3,255}){
   boolean expected=raw!=null&&raw>0&&raw<255&&unit!=null&&unit>=0&&unit<=2;
   if(Model.hasPressure(raw,unit)!=expected||Model.pressure(raw,unit).equals("—")==expected)throw new AssertionError("Pressure visibility");count++;
  }
  Integer[] wheelRaw={24,null,0,255};
  for(int i=0;i<4;i++){if(Model.hasPressure(wheelRaw[i],0)!=(i==0))throw new AssertionError("Partial wheel data");count++;}
  for(int i=0;i<6;i++){if(Model.doorCode(i,false)!=i||Model.doorCode(i,true)!=(i==3?4:i==4?3:i))throw new AssertionError("Door mapping");count+=2;}
  if(!Model.opening(0).equals("Closed")||!Model.opening(1).equals("Open")||!Model.opening(null).equals("Unknown")||!Model.opening(2).equals("Unknown"))throw new AssertionError("Door state");count+=4;
  Object[][] speeds={{null,"—"},{-1,"—"},{0,"0"},{82,"82"},{400,"400"},{401,"—"}};
  for(Object[] row:speeds){if(!Model.speed((Integer)row[0]).equals(row[1]))throw new AssertionError("Speed");count++;}
  Object[][] times={{null,"—"},{-1,"—"},{0,"0:00"},{59,"0:59"},{60,"—"},{255,"—"},{256,"1:00"},{280,"1:24"},{0xffffff,"—"},{0x1000000,"—"},{(65535<<8)|59,"65535:59"}};
  for(Object[] row:times){if(!Model.tripTime((Integer)row[0]).equals(row[1]))throw new AssertionError("Trip time "+row[0]);count++;}
  Object[][] distances={{null,"—"},{-1,"—"},{0,"0"},{62,"62"},{0xfffffe,"16777214"},{0xffffff,"—"},{0x1000000,"—"}};
  for(Object[] row:distances){if(!Model.tripDistance((Integer)row[0]).equals(row[1]))throw new AssertionError("Trip distance");count++;}
  Object[][] tenths={{null,"—"},{-1,"—"},{0,"0.0"},{1,"0.1"},{78,"7.8"},{443,"44.3"},{65534,"6553.4"},{65535,"—"},{65536,"—"}};
  for(Object[] row:tenths){if(!Model.tripTenths((Integer)row[0]).equals(row[1]))throw new AssertionError("Trip tenths");count++;}
  Object[][] efficiency={{null,"—"},{-1,"—"},{0,"—"},{1,"1000.0"},{50,"20.0"},{78,"12.8"},{100,"10.0"},{200,"5.0"},{65534,"0.0"},{65535,"—"},{65536,"—"}};
  for(Object[] row:efficiency){if(!Model.tripKmPerLiter((Integer)row[0]).equals(row[1]))throw new AssertionError("km/L conversion "+row[0]);count++;}
  Object[][] temperatures={{null,"—"},{0,"—"},{-1,"—"},{1290,"29.0 °C"},{1000,"0.0 °C"},{945,"-5.5 °C"},{0x10000000|1842,"84.2 °F"},{0x10000000|1320,"32.0 °F"},{0x10000000,"—"},{0x7fff,"—"},{0x10007fff,"—"},{0x2000050a,"—"},{3000,"—"}};
  for(Object[] row:temperatures){if(!Model.ambientTemperature((Integer)row[0]).equals(row[1]))throw new AssertionError("Ambient temperature "+row[0]);count++;}
  for(Integer value:new Integer[]{null,-1,0,1,2,255}){if(Model.boostActive(value)!=Integer.valueOf(1).equals(value))throw new AssertionError("Boost flag");count++;}
  if(Model.CLIMATE_CODES.length!=Model.CLIMATE_NAMES.length)throw new AssertionError("Climate names");count++;
  java.util.Set<Integer> climate=new java.util.HashSet<>();for(int code:Model.CLIMATE_CODES){if(!climate.add(code)||!Model.isClimateCode(code))throw new AssertionError("Climate subscription");for(Model.Setting setting:Model.SETTINGS)if(setting.feedback==code)throw new AssertionError("Climate overlaps setting");count++;}
  if(Model.isClimateCode(132)||Model.isClimateCode(1019))throw new AssertionError("Wrong climate code");count++;
  for(int bits=0;bits<4;bits++){
   int[] packet={46,53,11,bits<<4,0,1,115,0,0,138,0,0,188,74,0};int sum=0;for(int i=1;i<14;i++)sum+=packet[i];packet[14]=(255-sum)&255;
   if(!Integer.valueOf(bits).equals(Model.turnBits(packet)))throw new AssertionError("Turn packet");count++;
   int[] signed=packet.clone();for(int i=0;i<signed.length;i++)signed[i]=(byte)signed[i];if(!Integer.valueOf(bits).equals(Model.turnBits(signed)))throw new AssertionError("Signed turn packet");count++;
   packet[14]^=1;if(Model.turnBits(packet)!=null)throw new AssertionError("Bad checksum");count++;
   for(boolean left:new boolean[]{false,true})for(long age:new long[]{-1,0,3000,3001}){boolean expected=age>=0&&age<=3000&&(bits&(left?1:2))!=0;if(Model.turnActive(bits,left,age)!=expected)throw new AssertionError("Turn state");count++;}
  }
  if(Model.turnBits(null)!=null||Model.turnBits(new int[]{0})!=null||Model.turnActive(null,true,0)||Model.turnActive(4,true,0))throw new AssertionError("Missing turn data");count+=4;
  float progress=0;for(int i=0;i<10;i++)progress=Model.openingProgress(progress,1,.07f,.7f);
  if(Math.abs(progress-1)>.0001f)throw new AssertionError("Lid opens");count++;
  for(int i=0;i<10;i++)progress=Model.openingProgress(progress,0,.07f,.7f);
  if(Math.abs(progress)>.0001f)throw new AssertionError("Lid closes");count++;
  if(Model.openingProgress(.5f,null,.033f,.7f)!=0||Model.openingProgress(.5f,2,.033f,.7f)!=0)throw new AssertionError("Unknown opening reset");count+=2;
  if(Model.openingProgress(.5f,1,0,.7f)!=.5f||Model.openingProgress(.5f,1,-1,.7f)!=.5f)throw new AssertionError("No negative animation time");count+=2;
  if(Model.openingProgress(0,1,10,.7f)>.12f)throw new AssertionError("Frame delay clamp");count++;
  if(Model.openingProgress(.99f,1,.08f,.7f)!=1||Model.openingProgress(.01f,0,.08f,.7f)!=0)throw new AssertionError("No overshoot");count+=2;
  Integer[] flags={null,-1,0,1,2};
  for(Integer a:flags)for(Integer b:flags){int expected=java.util.Objects.equals(a,1)&&java.util.Objects.equals(b,0)?1:java.util.Objects.equals(a,0)&&java.util.Objects.equals(b,1)?-1:0;
   if(Model.inferredEnergy(a,b)!=expected)throw new AssertionError("Inferred flow flags");count++;}
  Model.EnergyState e=new Model.EnergyState(1,0,1,0,0,0);if(!e.engineCharge||e.regenCharge||e.direction!=1||!e.chargingSource().equals("Engine"))throw new AssertionError("Engine charging");count++;
  e=new Model.EnergyState(1,0,0,0,0,1);if(!e.regenCharge||e.engineCharge||e.engineDrive||e.batteryDrive||e.direction!=1||!e.chargingSource().equals("Wheels · regen"))throw new AssertionError("134+139 regeneration");count++;
  e=new Model.EnergyState(1,1,0,0,0,0);if(e.regenCharge||!e.chargingSource().equals("Source unknown"))throw new AssertionError("Old 134+135 pair must not imply regeneration");count++;
  e=new Model.EnergyState(0,0,0,1,0,0);if(!e.engineDrive||e.batteryDrive||e.direction!=0||!e.drivingSource().equals("Engine"))throw new AssertionError("Engine drive");count++;
  e=new Model.EnergyState(0,1,0,0,1,0);if(!e.batteryDrive||e.engineDrive||e.direction!=-1||!e.drivingSource().equals("Battery"))throw new AssertionError("Battery drive");count++;
  e=new Model.EnergyState(0,1,0,1,1,0);if(!e.engineDrive||!e.batteryDrive||!e.drivingSource().equals("Engine + battery"))throw new AssertionError("Combined drive");count++;
  e=new Model.EnergyState(0,0,0,0,1,1);if(e.batteryDrive||!e.drivingSource().equals("—"))throw new AssertionError("Old pair must not imply battery drive");count++;
  for(int mask=0;mask<64;mask++){Integer[] f=new Integer[6];for(int i=0;i<6;i++)f[i]=(mask>>i)&1;
   e=new Model.EnergyState(f);boolean expected=f[1]==1&&f[4]==1&&f[0]==0;
   if(e.batteryDrive!=expected)throw new AssertionError("135 + 138 truth table "+mask);count++;}
  e=new Model.EnergyState(1,0,1,1,0,0);if(!e.engineCharge||!e.engineDrive)throw new AssertionError("Charge while driving");count++;
  e=new Model.EnergyState(1,1,1,0,0,0);if(!e.engineCharge||!e.engineDrive||e.regenCharge||e.batteryDrive||e.direction!=1||!e.chargingSource().equals("Engine")||!e.drivingSource().equals("Engine"))throw new AssertionError("134+135+136 engine drive and charge");count++;
  for(int mask=0;mask<64;mask++){Integer[] f=new Integer[6];for(int i=0;i<6;i++)f[i]=(mask>>i)&1;
   e=new Model.EnergyState(f);
   if(e.engineDrive!=(f[3]==1||(f[0]==1&&f[1]==1&&f[2]==1)))throw new AssertionError("Engine drive truth table "+mask);count++;
   if(e.regenCharge!=(f[0]==1&&f[5]==1&&f[2]==0&&f[4]==0)||e.regenCharge&&e.engineCharge)throw new AssertionError("Regeneration exclusion "+mask);count++;}
  e=new Model.EnergyState(1,0,1,0,1,1);if(!e.conflict||e.direction!=0||e.engineCharge||e.batteryDrive)throw new AssertionError("Conflicting battery paths");count++;
  e=new Model.EnergyState(null,0,0,1,1,1);if(e.known||e.direction!=0||e.engineDrive)throw new AssertionError("Incomplete flags");count++;
  e=new Model.EnergyState(0,0,0,0,0,0);if(e.direction!=0||e.engineDrive||e.batteryDrive||e.engineCharge||e.regenCharge)throw new AssertionError("Idle");count++;
  System.out.println("Passed "+count+" model checks");
 }
}
