package com.workora.company.web;

import com.workora.common.api.ApiResponse;
import com.workora.company.dto.CompanyDtos;
import com.workora.company.service.CompanyService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/company")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('company:read')")
    public ApiResponse<CompanyDtos.CompanyResponse> get() {
        return ApiResponse.ok(companyService.get());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('company:write')")
    public ApiResponse<CompanyDtos.CompanyResponse> update(@Valid @RequestBody CompanyDtos.UpdateCompanyRequest request) {
        return ApiResponse.ok(companyService.update(request));
    }

    @PostMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('company:write')")
    public ApiResponse<CompanyDtos.CompanyResponse> uploadLogo(@RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(companyService.uploadLogo(file));
    }

    @DeleteMapping("/logo")
    @PreAuthorize("hasAuthority('company:write')")
    public ApiResponse<CompanyDtos.CompanyResponse> removeLogo() {
        return ApiResponse.ok(companyService.removeLogo());
    }

    @GetMapping("/logo")
    @PreAuthorize("hasAuthority('company:read')")
    public ResponseEntity<byte[]> logo() {
        CompanyService.LogoFile logo = companyService.loadLogo();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logo.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(logo.bytes());
    }
}
