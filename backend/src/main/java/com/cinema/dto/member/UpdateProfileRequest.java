package com.cinema.dto.member;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public class UpdateProfileRequest {
    @NotBlank(message = "Họ tên không được để trống")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;

    @Email(message = "Email không hợp lệ")
    @Size(max = 255, message = "Email tối đa 255 ký tự")
    private String email;

    @Pattern(regexp = "^(0\\d{9,10})?$", message = "Số điện thoại không hợp lệ")
    private String phone;

    private LocalDate birthDate;
    private String gender;
    @Pattern(regexp = "^\\d{0,20}$", message = "Số giấy tờ chỉ gồm tối đa 20 chữ số")
    private String identityNumber;
    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
    private String address;

    private boolean birthDatePresent;
    private boolean genderPresent;
    private boolean identityNumberPresent;
    private boolean addressPresent;

    public String fullName() { return fullName; }
    public String email() { return email; }
    public String phone() { return phone; }
    public LocalDate birthDate() { return birthDate; }
    public String gender() { return gender; }
    public String identityNumber() { return identityNumber; }
    public String address() { return address; }
    public boolean birthDatePresent() { return birthDatePresent; }
    public boolean genderPresent() { return genderPresent; }
    public boolean identityNumberPresent() { return identityNumberPresent; }
    public boolean addressPresent() { return addressPresent; }

    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setEmail(String email) { this.email = email; }
    public void setPhone(String phone) { this.phone = phone; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; this.birthDatePresent = true; }
    public void setGender(String gender) { this.gender = gender; this.genderPresent = true; }
    public void setIdentityNumber(String identityNumber) { this.identityNumber = identityNumber; this.identityNumberPresent = true; }
    public void setAddress(String address) { this.address = address; this.addressPresent = true; }
}
