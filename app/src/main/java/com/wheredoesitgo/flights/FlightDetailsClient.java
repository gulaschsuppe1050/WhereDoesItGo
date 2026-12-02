package com.wheredoesitgo.flights;

import android.os.Handler;
import android.os.Looper;

import com.wheredoesitgo.flights.core.AdsbdbApi;
import com.wheredoesitgo.flights.core.FlightDetails;
import com.wheredoesitgo.flights.core.FlightRoute;
import com.wheredoesitgo.flights.core.FlightState;

import org.json.JSONException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads the details of one flight from adsbdb. For now only the route. */
public class FlightDetailsClient{
    private static final int TIMEOUT_MS = 8_000;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler ui_handler = new Handler(Looper.getMainLooper());
    private final FlightDetailsListener listener;
    private final String user_agent;

    public FlightDetailsClient(String user_agent, FlightDetailsListener listener){
        this.user_agent = user_agent;
        this.listener = listener;
    }

    /** Starts loading in the background, the result comes through the listener. */
    public void request(FlightState state){
        executor.execute(() -> load(state));
    }

    /** Call in onDestroy(). */
    public void shutdown(){
        executor.shutdownNow();
    }

    // ##### Executor thread #####
    private void load(FlightState state){
        try{
            FlightRoute route = null;
            if(!state.callsign.isEmpty()){ //without a callsign there is nothing to look up
                route = loadRoute(state.callsign);
            }
            FlightDetails details = new FlightDetails(state, null, route); //aircraft data is not loaded yet
            ui_handler.post(() -> listener.onFlightDetails(details));
        }catch(Exception e){
            String message = e.getClass().getSimpleName() + ": " + e.getMessage(); //e.g. no internet, timeout
            ui_handler.post(() -> listener.onFlightDetailsError(state, message));
        }
    }

    /** @return the route, or null if adsbdb does not know the callsign */
    private FlightRoute loadRoute(String callsign) throws IOException, JSONException{
        HttpURLConnection connection = (HttpURLConnection) new URL(AdsbdbApi.routeUrl(callsign)).openConnection();
        try{
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", user_agent);

            int code = connection.getResponseCode();
            if(code == 404) return null; //unknown callsign, not an error
            if(code != 200) throw new IOException("HTTP " + code);
            return AdsbdbApi.parseRoute(HttpUtil.readBody(connection));
        }finally{
            connection.disconnect();
        }
    }
}