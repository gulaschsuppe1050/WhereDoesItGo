package com.wheredoesitgo.flights.core;

import org.json.JSONException;
import org.json.JSONObject;

/** Builds adsbdb queries and parses the answers. No networking here. */
public final class AdsbdbApi{
    public static final String BASE_URL = "https://api.adsbdb.com/v0";

    private AdsbdbApi(){
        //only static methods
    }

    public static String aircraftUrl(String icao24){
        return BASE_URL + "/aircraft/" + icao24;
    }

    public static String routeUrl(String callsign){
        return BASE_URL + "/callsign/" + callsign;
    }

    /** @return the aircraft, or null if adsbdb does not know it */
    public static AircraftInfo parseAircraft(String json) throws JSONException{
        JSONObject response = new JSONObject(json).optJSONObject("response"); //a text like "unknown aircraft" gives null
        if(response == null) return null;
        JSONObject a = response.optJSONObject("aircraft");
        if(a == null) return null;
        return new AircraftInfo(
                text(a, "registration"),
                text(a, "type"),
                text(a, "icao_type"),
                text(a, "manufacturer"),
                text(a, "registered_owner"),
                text(a, "url_photo_thumbnail"));
    }

    /** @return the route, or null if adsbdb does not know the callsign */
    public static FlightRoute parseRoute(String json) throws JSONException{
        JSONObject response = new JSONObject(json).optJSONObject("response");
        if(response == null) return null;
        JSONObject r = response.optJSONObject("flightroute");
        if(r == null) return null;
        JSONObject origin = r.optJSONObject("origin");
        JSONObject destination = r.optJSONObject("destination");
        if(origin == null || destination == null) return null; //a route without both ends is useless
        JSONObject airline = r.optJSONObject("airline");
        return new FlightRoute(
                text(r, "callsign"),
                airline == null ? "" : text(airline, "name"),
                parseAirport(origin),
                parseAirport(destination));
    }

    private static AirportInfo parseAirport(JSONObject a){
        return new AirportInfo(
                text(a, "icao_code"),
                text(a, "iata_code"),
                text(a, "name"),
                text(a, "municipality"),
                text(a, "country_name"),
                a.optDouble("latitude", Double.NaN),
                a.optDouble("longitude", Double.NaN));
    }

    /** Text value, or empty if it is missing or null. */
    private static String text(JSONObject o, String key){
        return o.isNull(key) ? "" : o.optString(key, "");
    }
}