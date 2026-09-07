package com.nexbytes.wpfacturaciondemo.admin;

import com.google.firebase.firestore.DocumentSnapshot;

public class Usuario {
    private String uid;
    private String identificador;
    private String nombre;
    private String rol;
    private String estado;
    private String carritoActivoId;

    public static Usuario desde(DocumentSnapshot doc) {
        Usuario u = new Usuario();
        u.uid = doc.getId();
        u.identificador = doc.getString("identificador");
        u.nombre = doc.getString("nombre");
        u.rol = doc.getString("rol");
        u.estado = doc.getString("estado");
        
        String cid = doc.getString("carrito_activo_id");
        u.carritoActivoId = (cid == null || cid.trim().isEmpty() || "null".equals(cid.trim())) ? null : cid.trim();
        return u;
    }

    public String getUid() { return uid; }
    public String getIdentificador() { return identificador; }
    public String getNombre() { return nombre; }
    public String getRol() { return rol; }
    public String getEstado() { return estado; }
    public String getCarritoActivoId() { return carritoActivoId; }
    public boolean isActivo() { return "ACTIVO".equals(estado); }
    public boolean esAdmin() { return "ADMIN".equals(rol); }
}