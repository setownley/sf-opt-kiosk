package com.smartfuel.forecourtcontroller;

import com.smartfuel.service.OPTService;

public class ForecourtControllerFactory {
    public static <T> ForecourtController getForecourtController(String type, int port, String ipAddress, ForecourtController.Callback<T> paramCallback){
        if("pss5000".equalsIgnoreCase(type)) return new PSS5000Service(ipAddress, port, paramCallback);
        else if("postec".equalsIgnoreCase(type)) return new POSTECService(ipAddress, port, paramCallback);
        else if ("sfcmicro".equalsIgnoreCase(type)) return  new SFCMICROService(ipAddress,port,paramCallback);

        return null;
    }
}
