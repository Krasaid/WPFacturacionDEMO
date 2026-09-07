package com.nexbytes.wpfacturaciondemo;

import com.nexbytes.wpfacturaciondemo.admin.ConfiguracionRecibo;

public class SessionManager {

    private static SessionManager instance;
    private String uid;
    private String rol;
    private String nombre;
    private String carritoActivoId;
    private boolean debeCambiarPin;
    private ConfiguracionRecibo configuracionRecibo;

    private SessionManager() {
    }

    public static synchronized SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager();
        }
        return instance;
    }

    public boolean haySesionActiva() {
        return uid != null && rol != null;
    }

    public String getRol() {
        return rol;
    }

    public String getUid() {
        return uid;
    }

    public String getNombre() {
        return nombre != null ? nombre : "Usuario";
    }

    public String getCarritoActivoId() {
        return carritoActivoId;
    }

    public boolean debeCambiarPin() {
        return debeCambiarPin;
    }

    public void marcarPinCambiado() {
        this.debeCambiarPin = false;
    }

    public ConfiguracionRecibo getConfiguracionRecibo() {
        return configuracionRecibo != null ? configuracionRecibo : ConfiguracionRecibo.porDefecto();
    }

    public void setConfiguracionRecibo(ConfiguracionRecibo configuracionRecibo) {
        this.configuracionRecibo = configuracionRecibo;
    }

    public void iniciarSesion(String uid, String rol) {
        iniciarSesion(uid, rol, "Usuario", null, false);
    }

    public void iniciarSesion(String uid, String rol, String nombre, String carritoActivoId) {
        iniciarSesion(uid, rol, nombre, carritoActivoId, false);
    }

    public void iniciarSesion(String uid, String rol, String nombre, String carritoActivoId, boolean debeCambiarPin) {
        this.uid = uid;
        this.rol = rol;
        this.nombre = nombre;
        this.carritoActivoId = carritoActivoId;
        this.debeCambiarPin = debeCambiarPin;
    }

    public void limpiarSesion() {
        this.uid = null;
        this.rol = null;
        this.nombre = null;
        this.carritoActivoId = null;
        this.debeCambiarPin = false;
        this.configuracionRecibo = null;
    }
}