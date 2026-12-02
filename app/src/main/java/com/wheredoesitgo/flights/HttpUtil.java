package com.wheredoesitgo.flights;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;

/** Small helper for reading HTTP answers. */
public final class HttpUtil{

    private HttpUtil(){
        //only static methods
    }

    public static String readBody(HttpURLConnection connection) throws IOException{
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
}