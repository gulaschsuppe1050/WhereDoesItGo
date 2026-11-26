package com.wheredoesitgo;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.util.Size;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
import androidx.camera.core.ZoomState;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.wheredoesitgo.orientation.LocationSource;
import com.wheredoesitgo.orientation.RotationSensor;
import com.wheredoesitgo.orientation.core.DeviceOrientation;
import com.wheredoesitgo.orientation.core.Rotation;
import com.wheredoesitgo.orientation.core.SkyDirection;

import org.opencv.android.OpenCVLoader;

import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    // ##### Views #####
    private PreviewView camera_preview;
    private TextView zoom_text;
    private ContrailOverlayView contrail_overlay;

    // ##### Camera #####
    private Camera camera; //null until the camera is bound
    private ScaleGestureDetector scale_detector;

    // ##### Orientation #####
    private TextView orientation_text;
    private RotationSensor rotation_sensor;
    private LocationSource location_source;
    private Location last_location;      //null until the first position
    private double declination_deg = 0; //0 until the first position, then from GeomagneticField

    // ##### Permission #####
    private final ActivityResultLauncher<String[]> permission_launcher = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), results -> {
        if(!hasPermission(Manifest.permission.CAMERA)){
            Toast.makeText(this, "Camera permission is required", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        startCamera();
        if(hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) location_source.start(); //location is optional
    });

    private boolean hasPermission(String permission){
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    // ##### Analysis #####
    private ExecutorService analysis_executor;
    private TextView status_text;


    @Override
    protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.ui_layer), (v, insets) -> {
            Insets system_bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(system_bars.left, system_bars.top, system_bars.right, system_bars.bottom); //keeps the texts away from status bar and navigation bar
            return insets;
        });

        // ##### OpenCV #####
        if(!OpenCVLoader.initLocal()){ //loads the native OpenCV library that is packed into the APK
            Toast.makeText(this, "OpenCV could not be loaded", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        camera_preview = findViewById(R.id.camera_preview);
        zoom_text = findViewById(R.id.zoom_text);
        setupZoom();
        contrail_overlay = findViewById(R.id.contrail_overlay);

        analysis_executor = Executors.newSingleThreadExecutor(); //one thread, frames are analyzed one after another
        status_text = findViewById(R.id.status_text);

        orientation_text = findViewById(R.id.orientation_text);
        rotation_sensor = new RotationSensor(this, this::onRotation);
        location_source = new LocationSource(this, this::onLocation);
        if(!rotation_sensor.isAvailable()) orientation_text.setText("no rotation vector sensor");

        if(hasPermission(Manifest.permission.CAMERA) && hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)){
            startCamera();
        }else{
            permission_launcher.launch(new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}); //startCamera() runs in the callback
        }
    }

    @Override
    protected void onDestroy(){
        super.onDestroy();
        if(analysis_executor != null) analysis_executor.shutdown(); //stop the analysis thread together with the activity
    }
    @Override
    protected void onResume(){
        super.onResume();
        rotation_sensor.start();
        if(hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) location_source.start();
    }

    @Override
    protected void onPause(){
        super.onPause();
        rotation_sensor.stop();   //sensors and GPS cost battery, so only while the app is visible
        location_source.stop();
    }

    // ##### Camera #####
    private void startCamera(){
        ListenableFuture<ProcessCameraProvider> provider_future = ProcessCameraProvider.getInstance(this);
        provider_future.addListener(() -> {
            try{
                ProcessCameraProvider provider = provider_future.get();

                ViewPort view_port = camera_preview.getViewPort(); //visible part of the camera image, depends on view size and scaleType
                if(view_port == null){ //PreviewView has no size yet, try again after the layout
                    camera_preview.post(this::startCamera);
                    return;
                }

                //preview: full resolution, 4:3
                ResolutionSelector preview_selector = new ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build();
                Preview preview = new Preview.Builder().setResolutionSelector(preview_selector).build();
                preview.setSurfaceProvider(camera_preview.getSurfaceProvider());

                //analysis: also 4:3, limited to about 1280x960
                ResolutionSelector analysis_selector = new ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).setResolutionStrategy(new ResolutionStrategy(new Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build();
                ImageAnalysis image_analysis = new ImageAnalysis.Builder().setResolutionSelector(analysis_selector).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build();
                image_analysis.setAnalyzer(analysis_executor, new ContrailAnalyzer(this::onContrailResult));

                //group: both use cases get the same visible area (crop rect)
                UseCaseGroup use_case_group = new UseCaseGroup.Builder().setViewPort(view_port).addUseCase(preview).addUseCase(image_analysis).build();

                provider.unbindAll(); //release any old binding before binding again
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, use_case_group);
                observeZoom();
            }catch(ExecutionException | InterruptedException e){
                Toast.makeText(this, "Camera could not be started", Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }
    // ##### Zoom #####
    private void setupZoom(){
        scale_detector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override
            public boolean onScale(ScaleGestureDetector detector){
                if(camera == null) return false; //camera not ready yet
                ZoomState zoom_state = camera.getCameraInfo().getZoomState().getValue();
                if(zoom_state == null) return false;
                float new_ratio = zoom_state.getZoomRatio() * detector.getScaleFactor();
                new_ratio = Math.max(zoom_state.getMinZoomRatio(), Math.min(new_ratio, zoom_state.getMaxZoomRatio())); //stay inside the range of the device
                camera.getCameraControl().setZoomRatio(new_ratio);
                return true;
            }
        });
        camera_preview.setOnTouchListener((v, event) -> {
            scale_detector.onTouchEvent(event);
            if(event.getAction() == MotionEvent.ACTION_UP) v.performClick(); //required by lint for custom touch handling
            return true;
        });
    }

    private void observeZoom(){
        camera.getCameraInfo().getZoomState().observe(this, state -> zoom_text.setText(String.format(Locale.US, "%.1fx", state.getZoomRatio())));
    }

    // ##### Results #####
    private void onContrailResult(ContrailResult result){
        runOnUiThread(() -> {
            contrail_overlay.setResult(result);
            status_text.setText(String.format(Locale.US, "%d contrails | %d ms | %dx%d", result.contrails.size(), result.processing_ms, result.frame_width, result.frame_height));
        });
    }

    // ##### Orientation #####
    private void onRotation(Rotation rotation, int accuracy){
        DeviceOrientation orientation = new DeviceOrientation(rotation, declination_deg);
        SkyDirection dir = orientation.cameraDirection();
        orientation_text.setText(String.format(Locale.US, "az %5.1f° | el %5.1f°\nsensor %s | decl %.1f°\n%s", dir.azimuth_deg, dir.elevation_deg, accuracyName(accuracy), declination_deg, locationLine()));
    }

    private void onLocation(Location location){
        last_location = location;
        GeomagneticField field = new GeomagneticField((float) location.getLatitude(), (float) location.getLongitude(), (float) location.getAltitude(), location.getTime());
        declination_deg = field.getDeclination(); //angle between true and magnetic north at this place and time, east positive
    }

    private String locationLine(){
        if(!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) return "GPS: no permission";
        if(last_location == null) return "GPS: waiting for fix";
        long age_s = (System.currentTimeMillis() - last_location.getTime()) / 1000;
        return String.format(Locale.US, "GPS %.5f, %.5f ±%.0f m (%d s old)", last_location.getLatitude(), last_location.getLongitude(), last_location.getAccuracy(), age_s);
    }

    private static String accuracyName(int accuracy){
        switch(accuracy){
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH: return "HIGH";
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: return "MEDIUM";
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW: return "LOW";
            default: return "UNRELIABLE";
        }
    }
}