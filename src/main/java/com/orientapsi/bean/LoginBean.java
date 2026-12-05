
package com.orientapsi.bean;

import com.orientapsi.dao.UsuarioDAO;
import com.orientapsi.model.Usuario;

import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;

import java.io.Serializable;

@Named("loginBean")
@SessionScoped
public class LoginBean implements Serializable {

    private static final long serialVersionUID = 1L;

    private String correo;
    private String clave;

    private Usuario usuarioLogueado;

    private final UsuarioDAO usuarioDAO = new UsuarioDAO();


    // =========================================
    // INICIAR SESION
    // =========================================

    public String iniciarSesion() {

        if (correo == null || correo.trim().isEmpty()
                || clave == null || clave.trim().isEmpty()) {

            limpiarCredenciales();

            return "index?faces-redirect=true";
        }

        Usuario usuarioAutenticado = usuarioDAO.validarLogin(
                correo.trim().toLowerCase(),
                clave
        );

        if (usuarioAutenticado == null) {

            usuarioLogueado = null;
            limpiarCredenciales();

            return "index?faces-redirect=true";
        }

        int rol = usuarioAutenticado.getIdRol();

        // VALIDAR ROLES AUTORIZADOS

        if (rol != 1 && rol != 2 && rol != 3) {

            usuarioLogueado = null;
            limpiarCredenciales();

            return "index?faces-redirect=true";
        }

        // RENOVAR IDENTIFICADOR DE SESION

        FacesContext facesContext =
                FacesContext.getCurrentInstance();

        if (facesContext != null) {

            HttpServletRequest request =
                    (HttpServletRequest) facesContext
                            .getExternalContext()
                            .getRequest();

            request.changeSessionId();
        }

        // GUARDAR USUARIO AUTENTICADO

        usuarioLogueado = usuarioAutenticado;

        limpiarCredenciales();

        // APLICAR PROTECCION DE CACHE

        configurarNoCache();

        // REDIRIGIR SEGUN ROL

        if (rol == 1) {

            return "admin?faces-redirect=true";

        } else if (rol == 2) {

            return "psicologo?faces-redirect=true";

        } else {

            return "paciente?faces-redirect=true";
        }
    }


    // =========================================
    // CERRAR SESION SEGURA
    // =========================================

    public String cerrarSesion() {

        // ELIMINAR USUARIO AUTENTICADO

        usuarioLogueado = null;

        limpiarCredenciales();

        // CONFIGURAR RESPUESTA SIN CACHE

        configurarNoCache();

        // INVALIDAR SESION HTTP

        FacesContext facesContext =
                FacesContext.getCurrentInstance();

        if (facesContext != null) {

            facesContext.getExternalContext()
                    .invalidateSession();
        }

        return "index?faces-redirect=true";
    }


    // =========================================
    // LIMPIAR CREDENCIALES
    // =========================================

    private void limpiarCredenciales() {

        correo = null;
        clave = null;
    }


    // =========================================
    // PREVENIR CACHE DEL NAVEGADOR
    // =========================================

    private void configurarNoCache() {

        FacesContext facesContext =
                FacesContext.getCurrentInstance();

        if (facesContext == null) {
            return;
        }

        facesContext.getExternalContext()
                .setResponseHeader(
                        "Cache-Control",
                        "no-store, no-cache, must-revalidate, private"
                );

        facesContext.getExternalContext()
                .setResponseHeader(
                        "Pragma",
                        "no-cache"
                );

        facesContext.getExternalContext()
                .setResponseHeader(
                        "Expires",
                        "0"
                );
    }


    // =========================================
    // VALIDAR SI HAY SESION
    // =========================================

    public boolean isSesionActiva() {

        return usuarioLogueado != null;
    }


    // =========================================
    // VALIDACION DE ROLES
    // =========================================

    public boolean isAdministrador() {

        return usuarioLogueado != null
                && usuarioLogueado.getIdRol() == 1;
    }


    public boolean isPsicologo() {

        return usuarioLogueado != null
                && usuarioLogueado.getIdRol() == 2;
    }


    public boolean isPaciente() {

        return usuarioLogueado != null
                && usuarioLogueado.getIdRol() == 3;
    }


    // =========================================
    // PROTEGER PANEL ADMINISTRADOR
    // =========================================

    public String verificarAdministrador() {

        configurarNoCache();

        if (isAdministrador()) {
            return null;
        }

        if (isPaciente()) {
            return "paciente?faces-redirect=true";
        }

        if (isPsicologo()) {
            return "psicologo?faces-redirect=true";
        }

        return "index?faces-redirect=true";
    }


    // =========================================
    // PROTEGER PANEL PACIENTE
    // =========================================

    public String verificarPaciente() {

        configurarNoCache();

        if (isPaciente()) {
            return null;
        }

        if (isAdministrador()) {
            return "admin?faces-redirect=true";
        }

        if (isPsicologo()) {
            return "psicologo?faces-redirect=true";
        }

        return "index?faces-redirect=true";
    }


    // =========================================
    // PROTEGER PANEL PSICOLOGO
    // =========================================

    public String verificarPsicologo() {

        configurarNoCache();

        if (isPsicologo()) {
            return null;
        }

        if (isAdministrador()) {
            return "admin?faces-redirect=true";
        }

        if (isPaciente()) {
            return "paciente?faces-redirect=true";
        }

        return "index?faces-redirect=true";
    }


    // =========================================
    // GETTERS Y SETTERS
    // =========================================

    public String getCorreo() {

        return correo;
    }

    public void setCorreo(String correo) {

        this.correo = correo;
    }

    public String getClave() {

        return clave;
    }

    public void setClave(String clave) {

        this.clave = clave;
    }

    public Usuario getUsuarioLogueado() {

        return usuarioLogueado;
    }

    public void setUsuarioLogueado(Usuario usuarioLogueado) {

        this.usuarioLogueado = usuarioLogueado;
    }
}
