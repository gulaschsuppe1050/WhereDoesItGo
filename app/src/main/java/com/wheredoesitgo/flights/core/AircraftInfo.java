package com.wheredoesitgo.flights.core;

/** Static data of an aircraft (from adsbdb). Missing texts are empty. */
public final class AircraftInfo{
    public final String registration;//e.g. OE-LBX
    public final String type;//e.g. A320 214
    public final String icao_type;//e.g. A320
    public final String manufacturer;
    public final String owner;//registered owner, usually the airline
    public final String photo_url;

    public AircraftInfo(String registration, String type, String icao_type, String manufacturer, String owner, String photo_url){
        this.registration = registration;
        this.type = type;
        this.icao_type = icao_type;
        this.manufacturer = manufacturer;
        this.owner = owner;
        this.photo_url = photo_url;
    }
}