
package com.orientapsi.facade;

import com.orientapsi.dao.HorarioDAO;
import com.orientapsi.model.HorarioDTO;

import java.util.List;

/**
 * Fachada para centralizar las operaciones
 * relacionadas con los horarios.
 */
public class HorarioFacade {

    private final HorarioDAO horarioDAO;

    public HorarioFacade() {
        this.horarioDAO = new HorarioDAO();
    }

    /**
     * Obtiene los horarios disponibles.
     */
    public List<HorarioDTO> obtenerHorariosDisponibles() {
        return horarioDAO.obtenerHorariosDisponibles();
    }
}
