package com.wheredoesitgo.orientation;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import androidx.annotation.NonNull;

/** Delivers GPS positions. The caller has to check the location permission before start(). */
public class LocationSource implements LocationListener{

    public interface Listener{
        void onLocation(Location location);
    }

    private final LocationManager location_manager;
    private final Listener listener;

    public LocationSource(Context context, Listener listener){
        location_manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        this.listener = listener;
    }

    @SuppressLint("MissingPermission") //checked by the caller
    public void start(){
        Location last = location_manager.getLastKnownLocation(LocationManager.GPS_PROVIDER); //can be old, but shows something right away
        if(last != null) listener.onLocation(last);
        location_manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper()); //every second, on the UI thread
    }

    public void stop(){
        location_manager.removeUpdates(this);
    }

    @Override
    public void onLocationChanged(@NonNull Location location){
        listener.onLocation(location);
    }

    //needed on Android 9 and older, otherwise the app crashes when these get called
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras){}

    @Override
    public void onProviderEnabled(@NonNull String provider){}

    @Override
    public void onProviderDisabled(@NonNull String provider){}
}