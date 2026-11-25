package com.wheredoesitgo;

import android.graphics.Rect;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import com.wheredoesitgo.contrails.core.ContrailDetector;

import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

/** Connects CameraX with the ContrailDetector. Runs on the analysis thread only. */
public class ContrailAnalyzer implements ImageAnalysis.Analyzer{

    /** Gets called on the analysis thread after every analyzed frame. */
    public interface ResultListener{
        void onResult(ContrailResult result);
    }

    private final ContrailDetector detector = new ContrailDetector();
    private final ResultListener listener;

    //reused buffers, so there is no new memory per frame
    private final Mat bgr_mat = new Mat();
    private final Mat upright_mat = new Mat();

    public ContrailAnalyzer(ResultListener listener){
        this.listener = listener;
    }

    // ##### Analysis #####
    @Override
    public void analyze(@NonNull ImageProxy image){
        try{
            long start_ms = SystemClock.elapsedRealtime();
            Mat frame = toUprightBgr(image);
            detector.process(frame);
            long processing_ms = SystemClock.elapsedRealtime() - start_ms;
            listener.onResult(new ContrailResult(detector.getLastContrails(), detector.getLastFronts(), frame.cols(), frame.rows(), processing_ms));
        }finally{
            image.close(); //without this CameraX stops sending new frames
        }
    }

    // ##### Conversion #####
    private Mat toUprightBgr(ImageProxy image){
        ImageProxy.PlaneProxy plane = image.getPlanes()[0]; //RGBA_8888 has one plane with 4 bytes per pixel
        Mat rgba_mat = new Mat(image.getHeight(), image.getWidth(), CvType.CV_8UC4, plane.getBuffer(), plane.getRowStride()); //wraps the camera buffer, no copy

        Rect crop_rect = image.getCropRect(); //part of the image that is visible in the preview
        Mat visible_mat = rgba_mat.submat(crop_rect.top, crop_rect.bottom, crop_rect.left, crop_rect.right); //no copy, only a view on the visible part
        Imgproc.cvtColor(visible_mat, bgr_mat, Imgproc.COLOR_RGBA2BGR); //copies into our own buffer, the detector expects BGR
        visible_mat.release();
        rgba_mat.release();

        switch(image.getImageInfo().getRotationDegrees()){
            case 90: Core.rotate(bgr_mat, upright_mat, Core.ROTATE_90_CLOCKWISE); return upright_mat;
            case 180: Core.rotate(bgr_mat, upright_mat, Core.ROTATE_180); return upright_mat;
            case 270: Core.rotate(bgr_mat, upright_mat, Core.ROTATE_90_COUNTERCLOCKWISE); return upright_mat;
            default: return bgr_mat;
        }
    }
}
