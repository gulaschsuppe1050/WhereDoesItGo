package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightSnapshot;
import com.wheredoesitgo.flights.core.FlightState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Collects the positions of all aircraft from the OpenSky snapshots of the last minutes. */
public class TrackHistory{
    private final long window_s; //how long positions are kept
    private final Map<String, List<TrackPoint>> points_by_icao24 = new HashMap<>();
    private FlightSnapshot latest; //null until the first snapshot

    public TrackHistory(long window_s){
        this.window_s = window_s;
    }

    public void add(FlightSnapshot snapshot){
        if(latest != null && snapshot.time_s == latest.time_s) return; //same data as last time, OpenSky only updates every 10 s
        latest = snapshot;

        for(FlightState f : snapshot.flights){
            if(!f.hasPosition()) continue;
            List<TrackPoint> points = points_by_icao24.get(f.icao24);
            if(points == null){
                points = new ArrayList<>();
                points_by_icao24.put(f.icao24, points);
            }
            double altitude_m = Double.isNaN(f.geo_altitude_m) ? f.baro_altitude_m : f.geo_altitude_m;
            points.add(new TrackPoint(snapshot.time_s, f.lat_deg, f.lon_deg, altitude_m, f.track_deg));
        }
        removeOld(snapshot.time_s);
    }

    /** Tracks of all aircraft that are in the air in the latest snapshot. */
    public List<FlightTrack> tracks(){
        List<FlightTrack> tracks = new ArrayList<>();
        if(latest == null) return tracks;
        for(FlightState f : latest.flights){
            if(!f.hasPosition() || f.on_ground) continue;
            List<TrackPoint> points = points_by_icao24.get(f.icao24);
            if(points == null) continue;
            tracks.add(new FlightTrack(f, new ArrayList<>(points))); //copy, the history keeps changing
        }
        return tracks;
    }

    private void removeOld(long now_s){
        Iterator<Map.Entry<String, List<TrackPoint>>> it = points_by_icao24.entrySet().iterator();
        while(it.hasNext()){
            List<TrackPoint> points = it.next().getValue();
            points.removeIf(p -> p.time_s < now_s - window_s);
            if(points.isEmpty()){
                it.remove(); //aircraft not seen for a while
            }
        }
    }
}