package com.smartfuel.enums;

public enum FuelPointState {
    FP_00H("Unconfigured"),
    FP_01H("Closed"),
    FP_02H("Idle"),
    FP_03H("Error"),
    FP_04H("Calling"),
    FP_05H("PreAuthorized"),
    FP_06H("Starting"),
    FP_07H("Starting_paused"),
    FP_08H("Starting_terminated"),
    FP_09H("Fuelling"),
    FP_0AH("Fuelling_paused"),
    FP_0BH("Fuelling_terminated"),
    FP_0CH("Unavailable"),
    FP_0DH("Unavailable_and_calling");

    // declaring private variable for getting values
    private String state;

    // getter method
    public String getState()
    {
        return this.state;
    }
    // enum constructor - cannot be public or protected
    private FuelPointState(String state)
    {
        this.state = state;
    }

}