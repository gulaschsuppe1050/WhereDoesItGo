package com.wheredoesitgo.orientation;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.wheredoesitgo.R;
import com.wheredoesitgo.flights.core.FlightState;
import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.ViewWedge;
import com.wheredoesitgo.orientation.core.WedgeShape;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.FolderOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Map of the debug panel: own position and the visible wedge. */
public class DebugMap{
    private static final double WEDGE_LENGTH_M = 80_000; //contrails are hardly visible further away
    private static final long MIN_UPDATE_MS = 200;       //redraw at most 5 times per second

    private final MapView map_view;
    private final Marker position_marker;
    private final Polygon wedge_polygon;
    private boolean centered = false; //center on the first position only, after that the user can move the map
    private long last_update_ms = 0;

    private static final double HEADING_LINE_S = 60; //the heading line shows where the aircraft will be in X seconds

    private final FolderOverlay flights_folder = new FolderOverlay();
    private final Drawable flight_icon;
    private final FlightClickListener flight_click_listener;
    private final Drawable selected_icon;
    private String selected_icao24 = "";                    //aircraft that was tapped last
    private List<FlightState> last_flights = new ArrayList<>(); //needed to redraw right after a tap

    public DebugMap(MapView map_view, FlightClickListener flightClickListener){
        this.map_view = map_view;
        flight_click_listener = flightClickListener;
        map_view.setTileSource(TileSourceFactory.MAPNIK); //standard OpenStreetMap style
        map_view.setMultiTouchControls(true);             //pinch to zoom the map
        map_view.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER); //no +/- buttons
        map_view.getController().setZoom(9.0);            //about 100 km across, the whole wedge fits

        wedge_polygon = new Polygon(map_view);
        wedge_polygon.getFillPaint().setColor(0x40FF0000); //transparent red
        wedge_polygon.getOutlinePaint().setColor(Color.RED);
        wedge_polygon.getOutlinePaint().setStrokeWidth(3);
        wedge_polygon.setEnabled(false); //hidden until there is a wedge
        wedge_polygon.setOnClickListener((clicked_polygon, clicked_map, clicked_point) -> false); //not handled: no bubble, the tap goes on to the map
        map_view.getOverlays().add(wedge_polygon);

        map_view.getOverlays().add(flights_folder);  //aircraft above the wedge
        position_marker = new Marker(map_view);
        position_marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM); //tip of the pin on the position
        position_marker.setTitle("you");
        map_view.getOverlays().add(position_marker);

        flight_icon = ContextCompat.getDrawable(map_view.getContext(), R.drawable.flight_dot);
        selected_icon = ContextCompat.getDrawable(map_view.getContext(), R.drawable.flight_dot_selected);
    }

    public void update(Location location, @Nullable ViewWedge wedge){
        long now_ms = SystemClock.elapsedRealtime();
        if(now_ms - last_update_ms < MIN_UPDATE_MS) return;
        last_update_ms = now_ms;

        GeoPosition observer = new GeoPosition(location.getLatitude(), location.getLongitude());
        GeoPoint observer_point = toGeoPoint(observer);
        position_marker.setPosition(observer_point);
        if(!centered){
            map_view.getController().setCenter(observer_point);
            centered = true;
        }

        if(wedge != null){
            List<GeoPoint> points = new ArrayList<>();
            for(GeoPosition p : WedgeShape.outline(observer, wedge, WEDGE_LENGTH_M)) points.add(toGeoPoint(p));
            wedge_polygon.setPoints(points);
            wedge_polygon.setEnabled(true);
        }else{
            wedge_polygon.setEnabled(false);
        }
        map_view.invalidate(); //redraw with the new overlays
    }

    /** Replaces the aircraft on the map. Only aircraft in the air with a position are shown. */
    /** Replaces the aircraft on the map. Only aircraft in the air with a position are shown. */
    public void showFlights(List<FlightState> flights){
        last_flights = flights;
        flights_folder.getItems().clear();
        for(FlightState f : flights){
            if(!f.hasPosition() || f.on_ground) continue;
            GeoPosition pos = new GeoPosition(f.lat_deg, f.lon_deg);
            boolean selected = f.icao24.equals(selected_icao24);

            if(!Double.isNaN(f.track_deg) && !Double.isNaN(f.velocity_ms)){
                Polyline heading_line = new Polyline(map_view);
                heading_line.setPoints(Arrays.asList(toGeoPoint(pos), toGeoPoint(pos.destination(f.track_deg, f.velocity_ms * HEADING_LINE_S))));
                heading_line.getOutlinePaint().setColor(selected ? 0xFFFFEB3B : 0xFF0057FF); //yellow if selected, else blue
                heading_line.getOutlinePaint().setStrokeWidth(4);
                heading_line.setOnClickListener((clicked_line, clicked_map, clicked_point) -> {
                    selectFlight(f);
                    return true; //handled, so no empty default bubble
                });
                flights_folder.add(heading_line);
            }

            Marker marker = new Marker(map_view);
            marker.setPosition(toGeoPoint(pos));
            marker.setIcon(selected ? selected_icon : flight_icon);
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            marker.setOnMarkerClickListener((clicked_marker, clicked_map) -> {
                selectFlight(f);
                return true; //handled, so no default bubble
            });
            flights_folder.add(marker);
        }
        map_view.invalidate();
    }
    private void selectFlight(FlightState f){
        selected_icao24 = f.icao24;
        map_view.post(() -> showFlights(last_flights)); //redraw so the dot turns yellow, but not while the map is still handling the tap
        flight_click_listener.onFlightClicked(f);
    }
    public void onResume(){
        map_view.onResume();
    }

    public void onPause(){
        map_view.onPause();
    }

    private static GeoPoint toGeoPoint(GeoPosition p){ return new GeoPoint(p.lat_deg, p.lon_deg); }
}