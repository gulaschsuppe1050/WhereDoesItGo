package com.wheredoesitgo.flights.core;

import java.util.Locale;

/** One aircraft from OpenSky. Missing numbers are NaN. Units: meters, m/s, degrees. */
public final class FlightState{
    public final String icao24;          //unique transponder address
    public final String callsign;        //empty if unknown
    public final String origin_country;
    public final long last_contact_s;    //unix time of the last message
    public final double lat_deg;
    public final double lon_deg;
    public final double baro_altitude_m; //barometric altitude
    public final double geo_altitude_m;  //GPS altitude
    public final boolean on_ground;
    public final double velocity_ms;     //ground speed
    public final double track_deg;       //direction over ground, 0 = north, clockwise
    public final double vertical_rate_ms;
    public final long position_time_s; //unix time of the position, 0 if unknown

    public FlightState(String icao24, String callsign, String origin_country, long position_time_s, long last_contact_s, double lat_deg, double lon_deg, double baro_altitude_m, double geo_altitude_m, boolean on_ground, double velocity_ms, double track_deg, double vertical_rate_ms){
        this.icao24 = icao24;
        this.callsign = callsign;
        this.origin_country = origin_country;
        this.position_time_s = position_time_s;
        this.last_contact_s = last_contact_s;
        this.lat_deg = lat_deg;
        this.lon_deg = lon_deg;
        this.baro_altitude_m = baro_altitude_m;
        this.geo_altitude_m = geo_altitude_m;
        this.on_ground = on_ground;
        this.velocity_ms = velocity_ms;
        this.track_deg = track_deg;
        this.vertical_rate_ms = vertical_rate_ms;
    }

    public boolean hasPosition(){
        return !Double.isNaN(lat_deg) && !Double.isNaN(lon_deg);
    }

    /** Name for display: callsign, or icao24 if there is none. */
    public String name(){
        return callsign.isEmpty() ? icao24 : callsign;
    }

    @Override
    public String toString(){
        return String.format(Locale.US, "%s %.4f,%.4f %.0f m %.0f m/s %.0f°", name(), lat_deg, lon_deg, baro_altitude_m, velocity_ms, track_deg);
    }
}