package com.purrprose.library;

import com.purrprose.common.ApiResponse;
import com.purrprose.library.dto.LibraryEntryDto;
import com.purrprose.library.dto.LibraryRequests.AddEntry;
import com.purrprose.library.dto.LibraryRequests.UpdateEntry;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/library")
@Validated
public class LibraryController {

    private final LibraryService library;

    public LibraryController(LibraryService library) {
        this.library = library;
    }

    /** One shelf (or all shelves when status is omitted), most recently updated first, plus per-shelf counts. */
    @GetMapping
    public ApiResponse<LibraryService.LibraryPage> list(@AuthenticationPrincipal UserPrincipal user,
                                                        @RequestParam(required = false) ReadingStatus status,
                                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                                        @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(library.list(user.id(), status, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LibraryEntryDto> add(@AuthenticationPrincipal UserPrincipal user, @Valid @RequestBody AddEntry req) {
        return ApiResponse.ok(library.add(user.id(), req.bookId(), req.fields()));
    }

    @PutMapping("/{id}")
    public ApiResponse<LibraryEntryDto> update(@AuthenticationPrincipal UserPrincipal user, @PathVariable Long id,
                                               @Valid @RequestBody UpdateEntry req) {
        return ApiResponse.ok(library.update(user.id(), id, req.fields()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal UserPrincipal user, @PathVariable Long id) {
        library.remove(user.id(), id);
    }
}
