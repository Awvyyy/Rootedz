package com.example.demo.user;

import com.example.demo.emailVerification.VerificationService;
import com.example.demo.branch.BranchRepository;
import com.example.demo.leaf.LeafRepository;
import com.example.demo.messaging.BranchLikeRepository;
import com.example.demo.messaging.LeafLikeRepository;
import com.example.demo.root.RootRepository;
import com.example.demo.social.SocialActorLock;
import com.example.demo.user.dto.request.*;
import com.example.demo.user.dto.response.ChangeUserDataResponse;
import com.example.demo.user.dto.response.CurrentUserResponse;
import com.example.demo.user.dto.response.DeleteUserResponse;
import com.example.demo.user.dto.response.GetUserResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationService verificationService;
    private final RootRepository rootRepository;
    private final BranchRepository branchRepository;
    private final LeafRepository leafRepository;
    private final BranchLikeRepository branchLikeRepository;
    private final LeafLikeRepository leafLikeRepository;
    private final SocialActorLock socialActorLock;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            VerificationService verificationService,
            RootRepository rootRepository,
            BranchRepository branchRepository,
            LeafRepository leafRepository,
            BranchLikeRepository branchLikeRepository,
            LeafLikeRepository leafLikeRepository,
            SocialActorLock socialActorLock
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.verificationService = verificationService;
        this.rootRepository = rootRepository;
        this.branchRepository = branchRepository;
        this.leafRepository = leafRepository;
        this.branchLikeRepository = branchLikeRepository;
        this.leafLikeRepository = leafLikeRepository;
        this.socialActorLock = socialActorLock;
    }

    @Transactional
    public ChangeUserDataResponse changeUserPassword (ChangePasswordRequest request, Long userId) {
        User user = validateUserById(userId);

        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wrong password"
            );
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())){
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Can't use old password"
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));

        return toResponse(user);
    }

    @Transactional
    public ChangeUserDataResponse changeUsername(ChangeUsernameRequest request, Long userId){

        String newUsername = UserIdentityNormalizer.canonicalUsername(request.newUsername());
        validateCanonicalUsername(newUsername);
        User user = validateUserById(userId);

        if (!user.getUsername().equalsIgnoreCase(newUsername)
                && userRepository.existsByUsernameIgnoreCase(newUsername)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Username is already registered"
            );
        }

        user.rename(newUsername);
        return toResponse(user);
    }

    @Transactional
    public ChangeUserDataResponse changeEmail(ChangeEmailRequest request, Long userId) {
        User user = validateUserById(userId);
        String newEmail = UserIdentityNormalizer.canonicalEmail(request.newEmail());

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wrong password"
            );
        }

        if (user.getEmail().equalsIgnoreCase(newEmail)) {
            return toResponse(user);
        }

        if (userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email is already registered"
            );
        }

        user.changeEmail(newEmail);
        user.setEmailVerified(false);
        verificationService.sendVerificationEmail(user);

        return toResponse(user);
    }

    @Transactional
    public ChangeUserDataResponse changeProfilePicture(ChangeProfilePictureRequest request, Long userId){

        User user = validateUserById(userId);

        if (Objects.equals(user.getProfilePictureUrl(), request.profilePictureUrl())){
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Choose new profile picture"
            );
        }

        user.setContainsProfilePicture(true);
        user.setProfilePictureUrl(request.profilePictureUrl());

        return toResponse(user);
    }

    @Transactional
    public ChangeUserDataResponse changeCountry(ChangeCountryRequest request, Long userId){

        String newCountryCode = CountryCodePolicy
                .normalizeIsoAlpha2(request.newCountryCode())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Country code must be a valid ISO 3166-1 alpha-2 code"
                ));
        User user = validateUserById(userId);

        if (user.getCountryCode().equals(newCountryCode)){
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Choose new country"
            );
        }

        user.setCountryCode(newCountryCode);

        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public GetUserResponse getUser (String username){
        String canonicalUsername = UserIdentityNormalizer.canonicalUsername(username);
        User user = userRepository.findByUsernameIgnoreCase(canonicalUsername)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        return new GetUserResponse(
                user.getUsername(),
                user.getContainsProfilePicture(),
                user.getProfilePictureUrl(),
                user.getCommends(),
                user.getMessages(),
                user.getCountryCode());
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUser(Long userId) {
        User user = validateUserById(userId);

        return new CurrentUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isEmailVerified(),
                user.isContainsProfilePicture(),
                user.getProfilePictureUrl(),
                user.getCountryCode(),
                user.getCommends(),
                user.getMessages(),
                user.getCreatedAt()
        );
    }

    @Transactional
    public void resendVerificationEmail(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));
        verificationService.resendVerificationEmail(user);
    }

    @Transactional
    public DeleteUserResponse deleteUser(DeleteUserRequest request, Long userId) {
        socialActorLock.acquire(userId);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wrong password"
            );
        }

        if (rootRepository.existsByUser_Id(userId)
                || branchRepository.existsByUser_Id(userId)
                || leafRepository.existsByUser_Id(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Delete your authored content before deleting the account"
            );
        }

        long lockedBranchCount = branchRepository
                .lockLikedBranchesForUpdate(userId);
        long lockedLeafCount = leafRepository
                .lockLikedLeavesForUpdate(userId);
        long lockedRecipientCount = userRepository
                .lockLikeRecipientsForUpdate(userId);

        removeCastLikesAndCounters(
                userId,
                lockedBranchCount,
                lockedLeafCount,
                lockedRecipientCount
        );

        userRepository.delete(user);
        userRepository.flush();

        return new DeleteUserResponse(
                "User: " + user.getUsername() + " deleted successfully"
        );
    }

    private ChangeUserDataResponse toResponse(User user) {
        return new ChangeUserDataResponse(
                user.getUsername(),
                user.getEmail(),
                user.getProfilePictureUrl(),
                user.isContainsProfilePicture(),
                user.getCountryCode(),
                user.getCommends(),
                user.getMessages()
        );
    }

    public User validateUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));
    }

    private void removeCastLikesAndCounters(
            Long userId,
            long branchLikeCount,
            long leafLikeCount,
            long recipientCount
    ) {
        requireAffectedRows(
                "Branch ratings",
                branchRepository.decrementRatingsLikedByUser(userId),
                branchLikeCount
        );
        requireAffectedRows(
                "Leaf ratings",
                leafRepository.decrementRatingsLikedByUser(userId),
                leafLikeCount
        );
        requireAffectedRows(
                "Helpful marks",
                userRepository.decrementHelpfulMarksFromLikesCastByUser(userId),
                recipientCount
        );
        requireAffectedRows(
                "Branch likes",
                branchLikeRepository.deleteAllByUserId(userId),
                branchLikeCount
        );
        requireAffectedRows(
                "Leaf likes",
                leafLikeRepository.deleteAllByUserId(userId),
                leafLikeCount
        );
    }

    private void requireAffectedRows(String subject, int actual, long expected) {
        if (actual != expected) {
            throw new IllegalStateException(
                    subject + " are inconsistent with cast likes"
            );
        }
    }

    private void validateCanonicalUsername(String username) {
        if (!UserIdentityNormalizer.hasValidUsernameLength(username)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Username must be between 3 and 33 characters after trimming"
            );
        }

        if (!UserIdentityNormalizer.isValidUsernameForWrite(username)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    UserIdentityNormalizer.USERNAME_WRITE_MESSAGE
            );
        }
    }
}
