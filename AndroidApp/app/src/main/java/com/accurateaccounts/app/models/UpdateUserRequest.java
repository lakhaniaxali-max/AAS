package com.accurateaccounts.app.models;

import com.google.gson.annotations.SerializedName;

public class UpdateUserRequest {
    @SerializedName("auth_id")
    private int authId;

    @SerializedName("user_id")
    private int userId;

    @SerializedName("username")
    private String username;

    @SerializedName("password")
    private String password;

    @SerializedName("first_name")
    private String firstName;

    @SerializedName("last_name")
    private String lastName;

    @SerializedName("email")
    private String email;

    @SerializedName("phone")
    private String phone;

    @SerializedName("role")
    private String role;

    @SerializedName("profile_pic")
    private String profilePic;

    public UpdateUserRequest(int authId, int userId, String username, String password,
                             String firstName, String lastName, String email, String phone,
                             String role, String profilePic) {
        this.authId = authId;
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
        this.role = role;
        this.profilePic = profilePic;
    }
}
