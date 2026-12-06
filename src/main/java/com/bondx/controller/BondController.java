package com.bondx.controller;

import com.bondx.dto.BondResponse;
import com.bondx.dto.CreateBondRequest;
import com.bondx.dto.UpdateBondRequest;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.service.BondService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/bonds")
public class BondController {

    private final BondService bondService;

    public BondController(BondService bondService) {
        this.bondService = bondService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BondResponse createBond(@Valid @RequestBody CreateBondRequest request) {
        return bondService.createBond(request);
    }

    @GetMapping
    public List<BondResponse> listBonds() {
        return bondService.listBonds();
    }

    @GetMapping("/{id}")
    public BondResponse getBond(@PathVariable Long id) {
        return bondService.getBond(id);
    }

    @GetMapping("/isin/{isin}")
    public BondResponse getBondByIsin(@PathVariable String isin) {
        return bondService.getBondByIsin(isin);
    }

    @PutMapping("/{id}")
    public BondResponse updateBond(
            @PathVariable Long id,
            @Valid @RequestBody UpdateBondRequest request) {
        return bondService.updateBond(id, request);
    }

    @GetMapping("/{id}/cash-flows")
    public List<ScheduleCashFlow> getCashFlows(
            @PathVariable Long id,
            @RequestParam(required = false) List<LocalDate> holidays) {
        return bondService.getCashFlowSchedule(id, holidays);
    }
}
