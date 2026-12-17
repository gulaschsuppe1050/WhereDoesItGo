package com.wheredoesitgo.flights.core;

/** An airport of a flight route (from adsbdb). */
public final class AirportInfo{
    public final String icao;//e.g. LOWW
    public final String iata;//e.g. VIE
    public final String name;
    public final String municipality;
    public final String country;
    public final double lat_deg;
    public final double lon_deg;

    public AirportInfo(String icao, String iata, String name, String municipality, String country, double lat_deg, double lon_deg){
        this.icao = icao;
        this.iata = iata;
        this.name = name;
        this.municipality = municipality;
        this.country = country;
        this.lat_deg = lat_deg;
        this.lon_deg = lon_deg;
    }

    /** Short name for display, e.g. "VIE Vienna". */
    public String shortName(){
        String code = iata.isEmpty() ? icao : iata;
        return municipality.isEmpty() ? code : code + " " + municipality;
    }

    /** IATA code if known (e.g. VIE), else ICAO code (e.g. LOWW). */
    public String code(){
        return iata.isEmpty() ? icao : iata;
    }
}