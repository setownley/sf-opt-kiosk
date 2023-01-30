package com.smartfuel.service;

import com.smartfuel.models.kiosk.AuthenticationRequest;
import com.smartfuel.models.kiosk.AuthenticationResponse;
import com.smartfuel.models.kiosk.TransactionRequest;
import com.smartfuel.models.kiosk.TransactionResponse;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.kiosk.ValidationRequest;
import com.smartfuel.models.kiosk.ValidationResponse;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface IKioskApiService {
    @POST("api/transaction")
    Call<TransactionResponse> addKioskTransaction(@Body TransactionRequest paramTransactionRequest, @Header("Authorization") String paramString);

    @POST("/api/kiosk/authenticate")
    Call<AuthenticationResponse> authenticateKiosk(@Body AuthenticationRequest paramAuthenticationRequest);

    @GET("/api/user/{userId}/kiosk")
    Call<UserResponse> getKioskUserDetail(@Path("userId") String paramString1, @Header("Authorization") String paramString2);

    @POST("/api/kiosk/valid")
    Call<ValidationResponse> validateKiosk(@Body ValidationRequest paramValidationRequest);
}
