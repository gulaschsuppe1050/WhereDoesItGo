package com.wheredoesitgo.flights;

import android.os.Handler;
import android.os.Looper;

import com.wheredoesitgo.flights.core.FlightSnapshot;
import com.wheredoesitgo.flights.core.OpenSkyApi;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Queries OpenSky (anonymous) every 10 s for the aircraft around the current position. */
public class FlightPoller{
    public static final long INTERVAL_S = 10;        //anonymous OpenSky data only changes every 10 s
    private static final double RADIUS_M = 80_000;//80km wedge
    private static final int TIMEOUT_MS = 8_000;//shorter than the interval, so requests do not pile up

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private final Handler ui_handler = new Handler(Looper.getMainLooper());
    private final FlightPollerListener listener;
    private final String user_agent;

    private ScheduledFuture<?> task;    //null while stopped, only used on the UI thread
    private volatile double[] position; //{lat, lon}, set on the UI thread, read on the executor thread

    public FlightPoller(String user_agent, FlightPollerListener listener){
        this.user_agent = user_agent;
        this.listener = listener;
    }

    public void setPosition(double lat_deg, double lon_deg){
        position = new double[]{lat_deg, lon_deg}; //new array, so the other thread never sees half an update
    }

    public void start(){
        if(task != null) return; //already running
        task = executor.scheduleWithFixedDelay(this::query, 0, INTERVAL_S, TimeUnit.SECONDS); //first query immediately
    }

    public void stop(){
        if(task == null) return;
        task.cancel(false); //a running request may finish
        task = null;
    }

    /** Call in onDestroy(). */
    public void shutdown(){
        executor.shutdownNow();
    }

    // ##### Executor thread #####
    private void query(){
        //catch everything: an uncaught exception would silently stop the periodic task
        try{
            double[] pos = position;
            if(pos == null){
                postError("waiting for GPS"); //no query without a position, saves credits
                return;
            }

            HttpURLConnection connection = (HttpURLConnection) new URL(OpenSkyApi.statesUrl(pos[0], pos[1], RADIUS_M)).openConnection();
            try{
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(TIMEOUT_MS);
                connection.setRequestProperty("User-Agent", user_agent);

                int code = connection.getResponseCode();
                String credits = connection.getHeaderField("X-Rate-Limit-Remaining"); //null if OpenSky does not send it
                if(code == 429){
                    postError("no credits left (HTTP 429)");
                    return;
                }
                if(code != 200){
                    postError("HTTP " + code);
                    return;
                }

                FlightSnapshot snapshot = OpenSkyApi.parse(readBody(connection));
                String credits_text = credits == null ? "?" : credits;
                ui_handler.post(() -> listener.onFlights(snapshot, credits_text));
            }finally{
                connection.disconnect();
            }
        }catch(Exception e){
            postError(e.getClass().getSimpleName() + ": " + e.getMessage()); //e.g. no internet, timeout, broken JSON
        }
    }

    private static String readBody(HttpURLConnection connection) throws IOException{
        try(InputStream in = connection.getInputStream()){
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while((n = in.read(buffer)) != -1){
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    private void postError(String message){
        ui_handler.post(() -> listener.onFlightError(message));
    }
}