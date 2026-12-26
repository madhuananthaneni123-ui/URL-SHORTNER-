package com.urlshortener.controller;

import com.urlshortener.exception.ShortUrlExpiredException;
import com.urlshortener.exception.ShortUrlNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ShortUrlNotFoundException.class)
    public Object handleNotFound(ShortUrlNotFoundException ex, HttpServletRequest request, Model model) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
        ModelAndView mv = new ModelAndView("error-page", HttpStatus.NOT_FOUND);
        mv.addObject("statusCode", 404);
        mv.addObject("errorTitle", "Link Not Found");
        mv.addObject("errorMessage", ex.getMessage());
        return mv;
    }

    @ExceptionHandler(ShortUrlExpiredException.class)
    public Object handleExpired(ShortUrlExpiredException ex, HttpServletRequest request) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.GONE).body(Map.of("error", ex.getMessage()));
        }
        ModelAndView mv = new ModelAndView("error-page", HttpStatus.GONE);
        mv.addObject("statusCode", 410);
        mv.addObject("errorTitle", "Link Expired");
        mv.addObject("errorMessage", ex.getMessage());
        return mv;
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && uri.startsWith("/api/");
    }
}
