public class User {

    // Attributes
    private int userId;
    private String username;
    private String email;
    private String password;
    private String role;

    // Constructor
    public User(int userId, String username, String email,
                String password, String role) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    // Getters
    public int getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getRole() {
        return role;
    }

    // Setters
    public void setUsername(String username) {
        this.username = username;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setRole(String role) {
        this.role = role;
    }

    // Login method
    public boolean login(String username, String password) {
        if (this.username.equals(username)
                && this.password.equals(password)) {
            System.out.println("Login successful!");
            return true;
        }

        System.out.println("Invalid username or password.");
        return false;
    }

    // Logout method
    public void logout() {
        System.out.println("User logged out successfully.");
    }

    // Update profile method
    public void updateProfile(String username, String email) {
        this.username = username;
        this.email = email;
        System.out.println("Profile updated successfully.");
    }

    // Display user information
    public void displayUserInfo() {
        System.out.println("User ID: " + userId);
        System.out.println("Username: " + username);
        System.out.println("Email: " + email);
        System.out.println("Role: " + role);
    }
}