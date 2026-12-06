package com.syu.launcher.dualpane;

import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Size;
import java.util.Arrays;

final class CameraDiagnostics {
    static String deviceError(int error){
        switch(error){case 1:return "CAMERA_IN_USE";case 2:return "MAX_CAMERAS_IN_USE";case 3:return "CAMERA_DISABLED";case 4:return "CAMERA_DEVICE";case 5:return "CAMERA_SERVICE";default:return "UNKNOWN_"+error;}
    }
    static String error(Throwable error){
        return error instanceof CameraAccessException?"CameraAccessException reason="+((CameraAccessException)error).getReason()+": "+error.getMessage():error.getClass().getSimpleName()+": "+error.getMessage();
    }
    static String describe(CameraManager manager,String id)throws CameraAccessException{
        CameraCharacteristics c=manager.getCameraCharacteristics(id);
        StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        return "ID="+id+" hardwareLevel="+c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            +" facing="+c.get(CameraCharacteristics.LENS_FACING)+" orientation="+c.get(CameraCharacteristics.SENSOR_ORIENTATION)
            +" physicalIds="+c.getPhysicalCameraIds()+" capabilities="+Arrays.toString(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES))
            +"\n  FPS ranges="+Arrays.toString(c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))
            +"\n  TextureView sizes="+(map==null?"none":Arrays.toString(map.getOutputSizes(SurfaceTexture.class)))
            +"\n  YUV_420_888 sizes="+(map==null?"none":Arrays.toString(map.getOutputSizes(ImageFormat.YUV_420_888)))
            +"\n  PRIVATE sizes="+(map==null?"none":Arrays.toString(map.getOutputSizes(ImageFormat.PRIVATE)))
            +"\n  output formats="+(map==null?"none":Arrays.toString(map.getOutputFormats()));
    }
    static Size best(Size[] sizes){
        if(sizes==null||sizes.length==0)return null;
        Size best=sizes[0];for(Size s:sizes)if(DirectCameraSpec.score(s.getWidth(),s.getHeight())<DirectCameraSpec.score(best.getWidth(),best.getHeight()))best=s;return best;
    }
}
