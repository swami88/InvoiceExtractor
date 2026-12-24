package com.invextract.invoice_extractor.domain;

import jakarta.persistence.Embeddable;
import java.util.Objects;

@Embeddable
public class VendorData {

    private String name;
    private String address;
    private String taxId;
    private String email;
    private String phone;

    public VendorData() {
    }

    public VendorData(String name, String address, String taxId, String email, String phone) {
        this.name = name;
        this.address = address;
        this.taxId = taxId;
        this.email = email;
        this.phone = phone;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getTaxId() {
        return taxId;
    }

    public void setTaxId(String taxId) {
        this.taxId = taxId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        VendorData that = (VendorData) o;
        return Objects.equals(name, that.name) &&
                Objects.equals(address, that.address) &&
                Objects.equals(taxId, that.taxId) &&
                Objects.equals(email, that.email) &&
                Objects.equals(phone, that.phone);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, address, taxId, email, phone);
    }
}
