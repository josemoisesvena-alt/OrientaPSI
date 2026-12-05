
package com.orientapsi.servlet;

import com.orientapsi.facade.HorarioFacade;
import com.orientapsi.model.HorarioDTO;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

@WebServlet("/api/horarios")
public class HorariosServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final HorarioFacade horarioFacade = new HorarioFacade();

    @Override
    protected void doGet(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try {
            List<HorarioDTO> horarios =
                    horarioFacade.obtenerHorariosDisponibles();

            StringBuilder json = new StringBuilder("[");

            for (int i = 0; i < horarios.size(); i++) {
                HorarioDTO h = horarios.get(i);

                if (i > 0) {
                    json.append(",");
                }

                json.append("{")
                        .append("\"idHorario\":").append(h.getIdHorario()).append(",")
                        .append("\"fecha\":\"").append(escapar(h.getFecha())).append("\",")
                        .append("\"horaInicio\":\"").append(escapar(h.getHoraInicio())).append("\",")
                        .append("\"horaFin\":\"").append(escapar(h.getHoraFin())).append("\",")
                        .append("\"modalidad\":\"").append(escapar(h.getModalidad())).append("\",")
                        .append("\"nombrePsicologo\":\"").append(escapar(h.getNombrePsicologo())).append("\",")
                        .append("\"apellidoPsicologo\":\"").append(escapar(h.getApellidoPsicologo()))
                        .append("\"}");
            }

            json.append("]");

            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(json.toString());

        } catch (Exception e) {
            response.setStatus(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR
            );

            response.getWriter().write(
                    "{\"error\":\"No se pudieron obtener los horarios.\"}"
            );
        }
    }

    private String escapar(String texto) {
        if (texto == null) {
            return "";
        }

        return texto
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
