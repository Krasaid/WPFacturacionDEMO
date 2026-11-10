package com.nexbytes.wpfacturaciondemo;

import androidx.annotation.VisibleForTesting;

import com.nexbytes.wpfacturaciondemo.admin.ConfiguracionRecibo;
import com.nexbytes.wpfacturaciondemo.util.ReporteFallos;

public class SessionManager {

    private static SessionManager instance;
    private String uid;
    private String rol;
    private String nombre;
    private String carritoActivoId;
    /** Nombre del carrito, ligado al id con el que se leyó. */
    private String idCarritoNombrado;
    private String nombreCarrito;
    private boolean debeCambiarPin;
    private ConfiguracionRecibo configuracionRecibo;

    private SessionManager() {
    }

    /** Sesión independiente del singleton, para simular varios usuarios en un solo proceso. */
    @VisibleForTesting
    public static SessionManager nuevaInstancia() {
        return new SessionManager();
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

    /** Rol ADMIN, como lo dispara RouterActivity. */
    public boolean esAdmin() {
        return "ADMIN".equals(rol);
    }

    public String getNombre() {
        return nombre != null ? nombre : "Usuario";
    }

    public String getCarritoActivoId() {
        return carritoActivoId;
    }

    /** Nombre del carrito activo, si ya se leyó en esta sesión; null si no (o si cambió el carrito). */
    public String getNombreCarritoActivo() {
        return carritoActivoId != null && carritoActivoId.equals(idCarritoNombrado) ? nombreCarrito : null;
    }

    public void setNombreCarrito(String carritoId, String nombre) {
        this.idCarritoNombrado = carritoId;
        this.nombreCarrito = nombre;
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
        if (this == instance) ReporteFallos.alIniciarSesion(uid, rol, carritoActivoId);
    }

    public void limpiarSesion() {
        this.uid = null;
        this.rol = null;
        this.nombre = null;
        this.carritoActivoId = null;
        this.idCarritoNombrado = null;
        this.nombreCarrito = null;
        this.debeCambiarPin = false;
        this.configuracionRecibo = null;
        if (this == instance) ReporteFallos.alCerrarSesion();
    }
}