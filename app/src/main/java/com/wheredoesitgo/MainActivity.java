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
import android.view.View;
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
import androidx.camera.core.ResolutionInfo;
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
import com.wheredoesitgo.contrails.core.LineSegment;
import com.wheredoesitgo.flights.FlightDetailsClient;
import com.wheredoesitgo.flights.FlightDetailsListener;
import com.wheredoesitgo.flights.FlightListFormatter;
import com.wheredoesitgo.flights.FlightPoller;
import com.wheredoesitgo.flights.FlightPollerListener;
import com.wheredoesitgo.flights.core.FlightDetails;
import com.wheredoesitgo.flights.core.FlightSnapshot;
import com.wheredoesitgo.flights.core.FlightState;
import com.wheredoesitgo.matching.core.ContrailMatch;
import com.wheredoesitgo.matching.core.ContrailMatcher;
import com.wheredoesitgo.matching.core.DetectedContrail;
import com.wheredoesitgo.matching.core.MatchInput;
import com.wheredoesitgo.matching.core.TrackHistory;
import com.wheredoesitgo.orientation.CameraSensorReader;
import com.wheredoesitgo.orientation.DebugMap;
import com.wheredoesitgo.orientation.LocationSource;
import com.wheredoesitgo.orientation.RotationSensor;
import com.wheredoesitgo.orientation.core.CameraFov;
import com.wheredoesitgo.orientation.core.CameraSensor;
import com.wheredoesitgo.orientation.core.DeviceOrientation;
import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.Rotation;
import com.wheredoesitgo.orientation.core.SkyDirection;
import com.wheredoesitgo.orientation.core.ViewWedge;

import org.opencv.android.OpenCVLoader;
import org.opencv.core.Point;
import org.osmdroid.config.Configuration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements FlightPollerListener, FlightDetailsListener {
    // ##### Views #####
    private PreviewView camera_preview;
    private TextView zoom_text;
    private ContrailOverlayView contrail_overlay;

    // ##### Camera #####
    private Camera camera; //null until the camera is bound
    private ScaleGestureDetector scale_detector;
    private Preview preview;            //needed for the stream size
    private CameraSensor camera_sensor; //null until the camera is bound

    // ##### Orientation #####
    private TextView orientation_text;
    private RotationSensor rotation_sensor;
    private LocationSource location_source;
    private Location last_location;      //null until the first position
    private double declination_deg = 0; //0 until the first position, then from GeomagneticField

    // ##### Flights #####
    private FlightPoller flight_poller;
    private TextView flight_list_text;
    private String last_flight_list = ""; //kept to show it together with an error
    private FlightDetailsClient flight_details_client;
    private TextView flight_details_text;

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

    // ##### Debug panel #####
    private View debug_panel;
    private DebugMap debug_map;

    // ##### Matching #####
    private static final long TRACK_WINDOW_S = 10 * 60; //keep flight positions of the last 10 minutes

    private final TrackHistory track_history = new TrackHistory(TRACK_WINDOW_S);
    private final ContrailMatcher contrail_matcher = new ContrailMatcher();
    private final Map<String, String> route_labels = new HashMap<>(); //icao24 -> "VIE -> FRA", "" while loading or unknown
    private DeviceOrientation last_orientation; //from the last sensor value, null at the start
    private CameraFov last_fov;
    private ViewWedge last_wedge;
    private String selected_icao24 = ""; //aircraft tapped on the map

    @Override
    protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);

        // ##### Map config #####
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(getPackageName()); //OSM blocks requests without a proper user agent
        Configuration.getInstance().setOsmdroidBasePath(new File(getCacheDir(), "osmdroid")); //app cache, no storage permission needed
        Configuration.getInstance().setOsmdroidTileCache(new File(getCacheDir(), "osmdroid/tiles"));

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

        debug_panel = findViewById(R.id.debug_panel);
        debug_map = new DebugMap(findViewById(R.id.debug_map), this::onFlightClicked);
        flight_details_text = findViewById(R.id.flight_details_text);
        flight_details_client = new FlightDetailsClient(getPackageName(), this);

        findViewById(R.id.debug_button).setOnClickListener(v -> {
            boolean show = debug_panel.getVisibility() != View.VISIBLE;
            debug_panel.setVisibility(show ? View.VISIBLE : View.GONE);
        });

        flight_list_text = findViewById(R.id.flight_list_text);

        orientation_text = findViewById(R.id.orientation_text);
        rotation_sensor = new RotationSensor(this, this::onRotation);
        location_source = new LocationSource(this, this::onLocation);

        flight_poller = new FlightPoller(getPackageName(), this);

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
        flight_poller.shutdown();
        flight_details_client.shutdown();
    }
    @Override
    protected void onResume(){
        super.onResume();
        rotation_sensor.start();
        if(hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) location_source.start();
        debug_map.onResume();
        if(debug_panel.getVisibility() == View.VISIBLE) flight_poller.start(); //continue if the panel was open
        flight_poller.start(); //flights are needed for the matching, not only for the debug panel
    }

    @Override
    protected void onPause(){
        super.onPause();
        rotation_sensor.stop();
        location_source.stop();
        debug_map.onPause();
        flight_poller.stop(); //no queries in the background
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
                preview = new Preview.Builder().setResolutionSelector(preview_selector).build();
                preview.setSurfaceProvider(camera_preview.getSurfaceProvider());

                //analysis: also 4:3, limited to about 1280x960
                ResolutionSelector analysis_selector = new ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).setResolutionStrategy(new ResolutionStrategy(new Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build();
                ImageAnalysis image_analysis = new ImageAnalysis.Builder().setResolutionSelector(analysis_selector).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build();
                image_analysis.setAnalyzer(analysis_executor, new ContrailAnalyzer(this::onContrailResult));

                //group: both use cases get the same visible area (crop rect)
                UseCaseGroup use_case_group = new UseCaseGroup.Builder().setViewPort(view_port).addUseCase(preview).addUseCase(image_analysis).build();

                provider.unbindAll(); //release any old binding before binding again
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, use_case_group);
                camera_sensor = CameraSensorReader.read(camera);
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
            contrail_overlay.setResult(result, matchContrails(result));
            status_text.setText(String.format(Locale.US, "%d contrails | %d ms | %dx%d", result.contrails.size(), result.processing_ms, result.frame_width, result.frame_height));
        });
    }

    // ##### Orientation #####
    private void onRotation(Rotation rotation, int accuracy){
        DeviceOrientation orientation = new DeviceOrientation(rotation, declination_deg);
        SkyDirection dir = orientation.cameraDirection();

        String fov_line = "fov: waiting for camera";
        ViewWedge wedge = null;
        CameraFov fov = currentFov();
        if(fov != null){
            wedge = ViewWedge.compute(orientation, fov);
            fov_line = String.format(Locale.US, "fov %4.1f° x %4.1f°\nwedge %s", fov.horizontalDeg(), fov.verticalDeg(), wedge);
        }

        last_orientation = orientation;
        last_fov = fov;
        last_wedge = wedge;

        orientation_text.setText(String.format(Locale.US, "az %5.1f° | el %5.1f°\nsensor %s | decl %.1f°\n%s\n%s", dir.azimuth_deg, dir.elevation_deg, accuracyName(accuracy), declination_deg, locationLine(), fov_line));

        if(debug_panel.getVisibility() == View.VISIBLE && last_location != null){
            debug_map.update(last_location, wedge); //only while the panel is open, there is nothing to draw without a position
        }
    }

    private void onLocation(Location location){
        last_location = location;
        GeomagneticField field = new GeomagneticField((float) location.getLatitude(), (float) location.getLongitude(), (float) location.getAltitude(), location.getTime());
        declination_deg = field.getDeclination(); //angle between true and magnetic north at this place and time, east positive
        flight_poller.setPosition(location.getLatitude(), location.getLongitude());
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

    private CameraFov currentFov(){
        if(camera == null || camera_sensor == null || preview == null) return null;
        ResolutionInfo resolution_info = preview.getResolutionInfo();
        ZoomState zoom_state = camera.getCameraInfo().getZoomState().getValue();
        if(resolution_info == null || zoom_state == null || camera_preview.getHeight() == 0) return null;

        Size stream_size = resolution_info.getResolution();
        double stream_aspect = Math.max(stream_size.getWidth(), stream_size.getHeight()) / (double) Math.min(stream_size.getWidth(), stream_size.getHeight()); //long / short side
        double view_aspect = camera_preview.getWidth() / (double) camera_preview.getHeight();
        return CameraFov.compute(camera_sensor, stream_aspect, zoom_state.getZoomRatio(), view_aspect);
    }

    // ##### Flights #####
    @Override
    public void onFlights(FlightSnapshot snapshot, String credits_remaining){
        track_history.add(snapshot);
        GeoPosition observer = last_location == null ? null : new GeoPosition(last_location.getLatitude(), last_location.getLongitude());
        last_flight_list = FlightListFormatter.format(snapshot, observer, credits_remaining);
        flight_list_text.setText(last_flight_list);
        debug_map.showFlights(snapshot.flights);
    }

    @Override
    public void onFlightError(String message){
        flight_list_text.setText("OpenSky: " + message + "\n\n" + last_flight_list); //keep the last list visible
    }

    private void onFlightClicked(FlightState state){
        selected_icao24 = state.icao24;
        flight_details_text.setText(state.name() + "\nloading route...");
        flight_details_client.request(state);
    }

    @Override
    public void onFlightDetails(FlightDetails details){
        if(details.route != null){
            route_labels.put(details.state.icao24, details.route.origin.code() + " -> " + details.route.destination.code()); //for the contrail labels
        }
        if(details.state.icao24.equals(selected_icao24)){ //only if this aircraft was tapped on the map
            String route = details.route == null ? "route unknown" : details.route.toString();
            flight_details_text.setText(details.state.name() + "\n" + route);
        }
    }

    @Override
    public void onFlightDetailsError(FlightState state, String message){
        if(state.icao24.equals(selected_icao24)){
            flight_details_text.setText(state.name() + "\nerror: " + message);
        }
    }

    // ##### Matching #####
    /** One label per contrail: "CALLSIGN (VIE -> FRA)", or "" if no flight fits. */
    private List<String> matchContrails(ContrailResult result){
        List<String> labels = new ArrayList<>();
        MatchInput input = buildMatchInput(result);
        if(input == null) return labels; //not ready or no contrails

        for(ContrailMatch match : contrail_matcher.match(input)){
            labels.add(match.flight == null ? "" : labelFor(match.flight));
        }
        return labels;
    }

    /** @return null if something is still missing (sensor, camera, GPS) or there is no contrail */
    private MatchInput buildMatchInput(ContrailResult result){
        if(result.contrails.isEmpty()) return null;
        if(last_orientation == null || last_fov == null || last_wedge == null || last_location == null) return null;

        List<DetectedContrail> contrails = new ArrayList<>();
        for(int i = 0; i < result.contrails.size(); i++){
            LineSegment line = result.contrails.get(i);
            Point front = result.fronts.get(i);
            double front_x = front == null ? Double.NaN : front.x;
            double front_y = front == null ? Double.NaN : front.y;
            contrails.add(new DetectedContrail(line.x1, line.y1, line.x2, line.y2, front_x, front_y));
        }

        GeoPosition observer = new GeoPosition(last_location.getLatitude(), last_location.getLongitude());
        long time_s = System.currentTimeMillis() / 1000;
        return new MatchInput(time_s, observer, last_location.getAltitude(), last_orientation, last_fov, last_wedge, result.frame_width, result.frame_height, contrails, track_history.tracks());
    }

    /** "CALLSIGN (VIE -> FRA)" if the route is known, else only the callsign. Loads the route once per aircraft. */
    private String labelFor(FlightState flight){
        String route = route_labels.get(flight.icao24);
        if(route == null){
            route_labels.put(flight.icao24, ""); //mark as requested, so the route is loaded only once
            flight_details_client.request(flight);
            return flight.name();
        }
        return route.isEmpty() ? flight.name() : flight.name() + " (" + route + ")";
    }
}