package com.wheredoesitgo.flights.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds OpenSky queries and parses the answers. No networking here. */
public final class OpenSkyApi{
    public static final String BASE_URL = "https://opensky-network.org/api/states/all";
    private static final double METERS_PER_DEGREE_LAT = 111_195; //one degree of latitude on the earth sphere

    private OpenSkyApi(){
        //only static methods
    }

    /** Query for a square area around the position. The area has to stay small to cost only 1 credit. */
    public static String statesUrl(double lat_deg, double lon_deg, double radius_m){
        double d_lat = radius_m / METERS_PER_DEGREE_LAT;
        double d_lon = d_lat / Math.cos(Math.toRadians(lat_deg)); //degrees of longitude get shorter towards the poles
        return String.format(Locale.US, "%s?lamin=%.4f&lomin=%.4f&lamax=%.4f&lomax=%.4f", BASE_URL, lat_deg - d_lat, lon_deg - d_lon, lat_deg + d_lat, lon_deg + d_lon);
    }

    public static FlightSnapshot parse(String json) throws JSONException{
        JSONObject root = new JSONObject(json);
        long time_s = root.getLong("time");
        List<FlightState> flights = new ArrayList<>();
        JSONArray states = root.optJSONArray("states"); //null if there is no aircraft in the area
        if(states != null){
            for(int i = 0; i < states.length(); i++){
                flights.add(parseState(states.getJSONArray(i)));
            }
        }
        return new FlightSnapshot(time_s, flights);
    }

    private static FlightState parseState(JSONArray s) throws JSONException{
        return new FlightState(
                s.getString(0),
                s.isNull(1) ? "" : s.getString(1).trim(), //callsigns are padded with spaces
                s.isNull(2) ? "" : s.getString(2),
                s.isNull(3) ? 0 : s.getLong(3), //time of the position
                s.isNull(4) ? 0 : s.getLong(4),
                number(s, 6), //latitude
                number(s, 5), //longitude, OpenSky has it before latitude
                number(s, 7),
                number(s, 13),
                !s.isNull(8) && s.getBoolean(8),
                number(s, 9),
                number(s, 10),
                number(s, 11));
    }

    /** Number at index i, or NaN if it is null. */
    private static double number(JSONArray s, int i) throws JSONException{
        return s.isNull(i) ? Double.NaN : s.getDouble(i);
    }
}