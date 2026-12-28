package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.AuthRefreshResponse;
import com.resumeanalyzer.dto.LoginResponse;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.SignupResponse;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.dto.UserSignupRequest;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.exception.DuplicateEmailException;
import com.resumeanalyzer.repository.UserRepository;
import com.resumeanalyzer.security.AccessTokenRevocationService;
import com.resumeanalyzer.security.JwtTokenService;
import com.resumeanalyzer.security.RefreshTokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AuthService {

    public static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenRevocationService accessTokenRevocationService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            RefreshTokenService refreshTokenService,
            AccessTokenRevocationService accessTokenRevocationService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.accessTokenRevocationService = accessTokenRevocationService;
    }

    @Transactional
    public AuthResult<SignupResponse> signup(UserSignupRequest request) {
        String cleanEmail = normalizeEmail(request.email());

        if (userRepository.existsByNormalizedEmail(cleanEmail)) {
            throw new DuplicateEmailException("Email already exists");
        }

        String hashedPassword = passwordEncoder.encode(request.password());
        User user = new User(request.name(), cleanEmail, hashedPassword);
        User saved = userRepository.save(user);

        JwtTokenService.IssuedAccessToken access = jwtTokenService.issueAccessToken(saved);
        RefreshTokenService.IssuedRefreshToken refresh = refreshTokenService.issueNewFamily(saved.getId());

        SignupResponse response = new SignupResponse(
                "User registered successfully",
                saved.getName(),
                saved.getEmail(),
                access.accessToken(),
                access.tokenType(),
                access.expiresIn()
        );
        return new AuthResult<>(response, refresh.rawToken());
    }

    @Transactional
    public AuthResult<LoginResponse> login(UserLoginRequest request) {
        String cleanEmail = normalizeEmail(request.email());

        Optional<User> userOptional = userRepository.findByNormalizedEmail(cleanEmail);
        if (userOptional.isEmpty()) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        User user = userOptional.get();
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        JwtTokenService.IssuedAccessToken access = jwtTokenService.issueAccessToken(user);
        RefreshTokenService.IssuedRefreshToken refresh = refreshTokenService.issueNewFamily(user.getId());

        LoginResponse response = LoginResponse.success(
                "Login successful",
                user.getName(),
                user.getEmail(),
                access.accessToken(),
                access.tokenType(),
                access.expiresIn()
        );
        return new AuthResult<>(response, refresh.rawToken());
    }

    public AuthResult<AuthRefreshResponse> refresh(String rawRefreshToken) {
        // RefreshTokenService.rotate manages its own locked TransactionTemplate boundary so
        // concurrent refreshes serialize cleanly without SQLite read-to-write deadlocks.
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(rawRefreshToken);

        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> {
                    refreshTokenService.revokeAllForUser(rotated.userId());
                    return new BadCredentialsException("Account is no longer active.");
                });

        JwtTokenService.IssuedAccessToken access = jwtTokenService.issueAccessToken(user);
        AuthRefreshResponse response = new AuthRefreshResponse(
                access.accessToken(),
                access.tokenType(),
                access.expiresIn(),
                user.getName(),
                normalizeEmail(user.getEmail())
        );
        return new AuthResult<>(response, rotated.successor().rawToken());
    }

    @Transactional
    public MessageResponse logout(String rawRefreshToken) {
        refreshTokenService.revokeToken(rawRefreshToken);
        return new MessageResponse("Logged out successfully");
    }

    @Transactional
    public MessageResponse logoutAll(Long userId) {
        refreshTokenService.revokeAllForUser(userId);
        accessTokenRevocationService.revokeAllAccessTokensForUser(userId);
        return new MessageResponse("Logged out from all sessions");
    }

    private String normalizeEmail(String email) {
        return email != null ? email.trim().toLowerCase() : "";
    }

    public record AuthResult<T>(T body, String rawRefreshToken) {}
}
