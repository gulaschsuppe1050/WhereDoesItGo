package com.wheredoesitgo.orientation;

import android.graphics.Color;
import android.location.Location;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.ViewWedge;
import com.wheredoesitgo.orientation.core.WedgeShape;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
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

    public DebugMap(MapView map_view){
        this.map_view = map_view;
        map_view.setTileSource(TileSourceFactory.MAPNIK); //standard OpenStreetMap style
        map_view.setMultiTouchControls(true);             //pinch to zoom the map
        map_view.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER); //no +/- buttons
        map_view.getController().setZoom(9.0);            //about 100 km across, the whole wedge fits

        wedge_polygon = new Polygon(map_view);
        wedge_polygon.getFillPaint().setColor(0x40FF0000); //transparent red
        wedge_polygon.getOutlinePaint().setColor(Color.RED);
        wedge_polygon.getOutlinePaint().setStrokeWidth(3);
        wedge_polygon.setEnabled(false); //hidden until there is a wedge
        map_view.getOverlays().add(wedge_polygon);

        position_marker = new Marker(map_view);
        position_marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM); //tip of the pin on the position
        position_marker.setTitle("you");
        map_view.getOverlays().add(position_marker);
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

    public void onResume(){
        map_view.onResume();
    }

    public void onPause(){
        map_view.onPause();
    }

    private static GeoPoint toGeoPoint(GeoPosition p){ return new GeoPoint(p.lat_deg, p.lon_deg); }
}