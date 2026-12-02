package com.wheredoesitgo.flights;

import androidx.annotation.Nullable;

import com.wheredoesitgo.flights.core.FlightSnapshot;
import com.wheredoesitgo.flights.core.FlightState;
import com.wheredoesitgo.orientation.core.GeoPosition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Turns a FlightSnapshot into a short text table for the debug panel. */
public final class FlightListFormatter{

    private FlightListFormatter(){
        //only static methods
    }

    public static String format(FlightSnapshot snapshot, @Nullable GeoPosition observer, String credits_remaining){
        List<FlightState> flights = new ArrayList<>(snapshot.flights); //copy, the snapshot list cannot be sorted
        flights.sort(Comparator.comparingDouble(f -> distanceKm(observer, f))); //nearest first, unknown distance (NaN) at the end

        long age_s = System.currentTimeMillis() / 1000 - snapshot.time_s;
        StringBuilder text = new StringBuilder();
        text.append(String.format(Locale.US, "%d flights | %d s old\ncredits left: %s\n\n", flights.size(), age_s, credits_remaining));
        text.append("call     dist  alt  kmh deg\n");
        for(FlightState f : flights){
            if(f.on_ground)continue;
            text.append(String.format(Locale.US, "%-8s%4skm %4s %4s %3s°\n",
                    f.name(),
                    whole(distanceKm(observer, f)),
                    oneDecimal(f.baro_altitude_m / 1000), //altitude in km
                    whole(f.velocity_ms * 3.6),           //m/s to km/h
                    whole(f.track_deg)));
        }
        return text.toString();
    }

    private static double distanceKm(@Nullable GeoPosition observer, FlightState f){
        if(observer == null || !f.hasPosition()) return Double.NaN;
        return observer.distanceTo(new GeoPosition(f.lat_deg, f.lon_deg)) / 1000;
    }

    private static String whole(double value){
        return Double.isNaN(value) ? "-" : String.format(Locale.US, "%.0f", value);
    }

    private static String oneDecimal(double value){
        return Double.isNaN(value) ? "-" : String.format(Locale.US, "%.1f", value);
    }
}