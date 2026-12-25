package com.accurateaccounts.app.models;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class UpdateClientRequest {
    @SerializedName("auth_id")
    private int authId;

    @SerializedName("client_id")
    private int clientId;

    @SerializedName("username")
    private String username;

    @SerializedName("password")
    private String password;

    @SerializedName("company_name")
    private String companyName;

    @SerializedName("contact_person")
    private String contactPerson;

    @SerializedName("email")
    private String email;

    @SerializedName("gstin")
    private String gstin;

    @SerializedName("pan_number")
    private String panNumber;

    @SerializedName("profile_pic")
    private String profilePic;

    @SerializedName("contacts")
    private List<ClientContactItem> contacts;

    public static class ClientContactItem {
        @SerializedName("contact_name")
        private String contactName;

        @SerializedName("phone")
        private String phone;

        @SerializedName("email")
        private String email;

        public ClientContactItem(String contactName, String phone, String email) {
            this.contactName = contactName;
            this.phone = phone;
            this.email = email;
        }
    }

    public UpdateClientRequest(int authId, int clientId, String username, String password,
                               String companyName, String contactPerson, String email,
                               String gstin, String panNumber, String profilePic,
                               List<ClientContactItem> contacts) {
        this.authId = authId;
        this.clientId = clientId;
        this.username = username;
        this.password = password;
        this.companyName = companyName;
        this.contactPerson = contactPerson;
        this.email = email;
        this.gstin = gstin;
        this.panNumber = panNumber;
        this.profilePic = profilePic;
        this.contacts = contacts;
    }
}
