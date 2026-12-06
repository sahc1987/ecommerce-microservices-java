package com.saulhernandez.ecommerce.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

  record Body(@NotBlank String name) {}

  @RestController
  static class TestController {
    @GetMapping("/domain")
    void domain() {
      throw new DomainException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "Not enough stock.");
    }

    @GetMapping("/boom")
    void boom() {
      throw new IllegalStateException("secret internals");
    }

    @PostMapping("/validate")
    void validate(@Valid @RequestBody Body body) {}
  }

  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(new TestController())
          .setControllerAdvice(new ApiExceptionHandler())
          .build();

  @Test
  void domainExceptionUsesItsStatusAndCode() throws Exception {
    mvc.perform(get("/domain"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
        .andExpect(jsonPath("$.detail").value("Not enough stock."));
  }

  @Test
  void unexpectedErrorHidesInternals() throws Exception {
    mvc.perform(get("/boom"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value("Something went wrong."));
  }

  @Test
  void validationListsFieldErrors() throws Exception {
    mvc.perform(
            post("/validate").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[0].field").value("name"));
  }
}
