package com.example.product_service.controller;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(MethodArgumentNotValidException.class)
 public ResponseEntity<?> validation(MethodArgumentNotValidException ex) {
  Map<String,String> fields=new LinkedHashMap<>();
  ex.getBindingResult().getFieldErrors().forEach(e -> fields.put(e.getField(),e.getDefaultMessage()));
  return ResponseEntity.badRequest().body(Map.of("message","Dữ liệu không hợp lệ", "errors",fields));
 }
 @ExceptionHandler(ResponseStatusException.class)
 public ResponseEntity<?> status(ResponseStatusException ex) {
  return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message",Objects.toString(ex.getReason(),"Yêu cầu không hợp lệ")));
 }
 @ExceptionHandler(DataIntegrityViolationException.class)
 public ResponseEntity<?> conflict(DataIntegrityViolationException ex) {
  return ResponseEntity.status(409).body(Map.of("message","Dữ liệu trùng hoặc đang được sử dụng. Hãy kiểm tra mã SKU và các liên kết."));
 }
 @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class, org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
 public ResponseEntity<?> malformed(Exception ex) {
  return ResponseEntity.badRequest().body(Map.of("message","JSON hoặc tham số không đúng định dạng"));
 }
}
